package dev.railroadide.railroad.minecraft.music.vorbis;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the Vorbis encoder by decoding its output with JOrbis, an independent decoder.
 */
public class VorbisEncoderTest {
    private static final int SAMPLE_RATE = 44100;

    /**
     * The fast transform matches the textbook definition.
     */
    @Test
    public void transformMatchesDirectDefinition() {
        int size = 64;
        var random = new Random(4);
        double[] input = new double[size];
        for (int index = 0; index < size; index++) {
            input[index] = random.nextDouble() * 2 - 1;
        }

        double[] output = new double[size / 2];
        new ModifiedDiscreteCosineTransform(size).forward(input, output);
        for (int frequency = 0; frequency < size / 2; frequency++) {
            double expected = 0;
            for (int index = 0; index < size; index++) {
                expected += input[index]
                    * Math.cos(2 * Math.PI / size * (index + 0.5 + size / 4.0) * (frequency + 0.5));
            }

            assertEquals(expected, output[frequency], 1e-9, "coefficient " + frequency);
        }
    }

    /**
     * Huffman lengths always form a complete prefix code that the Vorbis codeword assignment accepts.
     */
    @Test
    public void huffmanCodesAreCompleteAndPrefixFree() {
        double[] weights = {9, 1, 1, 30, 4, 4, 0.001, 2};

        int[] lengths = VorbisCodebook.huffmanLengths(weights);
        double kraft = 0;
        for (int length : lengths) {
            kraft += Math.pow(2, -length);
        }

        assertEquals(1.0, kraft, 1e-12);
        int[] codewords = VorbisCodebook.assignCodewords(lengths);
        for (int first = 0; first < lengths.length; first++) {
            for (int second = 0; second < lengths.length; second++) {
                if (first == second || lengths[first] > lengths[second])
                    continue;

                int prefix = codewords[second] >>> (lengths[second] - lengths[first]);
                assertTrue(prefix != codewords[first], "codeword " + first + " prefixes " + second);
            }
        }

        assertArrayEquals(new int[]{0b00, 0b0100, 0b0101, 0b0110, 0b0111, 0b10, 0b110, 0b111},
            VorbisCodebook.assignCodewords(new int[]{2, 4, 4, 4, 4, 2, 3, 3}));
    }

    /**
     * Ogg pages carry a valid checksum.
     */
    @Test
    public void oggChecksumMatchesKnownValue() {
        assertEquals(0x89A1897F, OggPageWriter.crc("123456789".getBytes(StandardCharsets.US_ASCII)));
    }

    /**
     * A tone survives the round trip with its length, pitch and level intact.
     */
    @Test
    public void toneRoundTripsThroughIndependentDecoder() throws Exception {
        int length = SAMPLE_RATE + 1234;
        float[] input = new float[length];
        for (int index = 0; index < length; index++) {
            double time = (double) index / SAMPLE_RATE;
            input[index] = (float) (0.5 * Math.sin(2 * Math.PI * 440 * time)
                + 0.2 * Math.sin(2 * Math.PI * 1320 * time));
        }

        byte[] encoded = VorbisEncoder.encode(input, SAMPLE_RATE, VorbisEncoder.DEFAULT_QUALITY);
        var decoded = OggVorbisDecoder.decode(encoded);
        assertEquals(SAMPLE_RATE, decoded.sampleRate());
        assertEquals(1, decoded.channels());
        assertEquals(length, decoded.samples().length);
        double signalToNoise = signalToNoise(input, decoded.samples());
        assertTrue(signalToNoise > 25, "signal to noise " + signalToNoise + " dB");
        assertTrue(encoded.length < length * 2 / 4, "encoded size " + encoded.length);
    }

    /**
     * Music-like material with noise, silence and transients decodes cleanly at every quality.
     */
    @Test
    public void everyQualityDecodes() throws Exception {
        int length = SAMPLE_RATE * 2;
        float[] input = new float[length];
        var random = new Random(7);
        for (int index = 0; index < length; index++) {
            double time = (double) index / SAMPLE_RATE;
            double value = 0;
            if (time > 0.25 && time < 1.5) {
                value += 0.4 * Math.sin(2 * Math.PI * 220 * time) * Math.exp(-(time - 0.25) * 2);
            }

            if (time > 1.0) {
                value += 0.3 * (random.nextDouble() * 2 - 1) * Math.exp(-(time - 1.0) * 8);
            }

            if (index % 11025 == 0) {
                value += 0.9;
            }

            input[index] = (float) value;
        }

        double previous = 0;
        for (int quality = VorbisEncoder.MINIMUM_QUALITY; quality <= VorbisEncoder.MAXIMUM_QUALITY; quality += 5) {
            byte[] encoded = VorbisEncoder.encode(input, SAMPLE_RATE, quality);
            var decoded = OggVorbisDecoder.decode(encoded);
            assertEquals(length, decoded.samples().length);
            double signalToNoise = signalToNoise(input, decoded.samples());
            assertTrue(signalToNoise > 12 + quality, "quality " + quality + ": " + signalToNoise + " dB");
            assertTrue(signalToNoise >= previous - 1, "quality " + quality + " is worse than lower settings");
            previous = signalToNoise;
        }
    }

    /**
     * Silence and very short input still produce a valid file.
     */
    @Test
    public void silenceAndShortInputDecode() throws Exception {
        for (int length : new int[]{0, 1, 100, 4096}) {
            var decoded = OggVorbisDecoder.decode(VorbisEncoder.encode(new float[length], 22050, 5));
            assertEquals(length, decoded.samples().length);
            for (float sample : decoded.samples()) {
                assertEquals(0, sample, 1e-6);
            }
        }

        assertThrows(IllegalArgumentException.class, () -> VorbisEncoder.encode(new float[10], 0, 5));
    }

    private static double signalToNoise(float[] expected, float[] actual) {
        double signal = 0;
        double noise = 0;
        for (int index = 0; index < expected.length; index++) {
            signal += expected[index] * (double) expected[index];
            double difference = expected[index] - actual[index];
            noise += difference * difference;
        }

        return 10 * Math.log10(signal / Math.max(noise, 1e-30));
    }
}
