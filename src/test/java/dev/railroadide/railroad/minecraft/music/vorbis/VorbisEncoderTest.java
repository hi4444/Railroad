package dev.railroadide.railroad.minecraft.music.vorbis;

import dev.railroadide.railroad.minecraft.music.SynthVoice;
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
            // Perceptual coding hides noise under louder sound, so plain signal to noise stays modest.
            assertTrue(signalToNoise > 6 + quality, "quality " + quality + ": " + signalToNoise + " dB");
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

    /**
     * Music compresses far below 16-bit PCM, and silence costs almost nothing, because codebooks are fitted to each
     * file.
     */
    @Test
    public void musicCompressesAndSilenceIsTiny() throws Exception {
        int length = SAMPLE_RATE * 6;
        float[] music = new float[length];
        int[] melody = {60, 64, 67, 72, 67, 64, 62, 65};

        for (int note = 0; note < 24; note++) {
            int start = note * length / 24;
            float[] sound = SynthVoice.ELECTRIC_PIANO.render(
                melody[note % melody.length], 0.2, SAMPLE_RATE);
            float[] drum = (note % 2 == 0
                ? SynthVoice.KICK
                : SynthVoice.SNARE).render(36, 0.1, SAMPLE_RATE);
            for (int index = 0; index < sound.length && start + index < length; index++) {
                music[start + index] += 0.4f * sound[index];
            }

            for (int index = 0; index < drum.length && start + index < length; index++) {
                music[start + index] += 0.3f * drum[index];
            }
        }

        byte[] encoded = VorbisEncoder.encode(music, SAMPLE_RATE, VorbisEncoder.DEFAULT_QUALITY);
        assertTrue(encoded.length < length * 2 / 6, "encoded size " + encoded.length + " for " + length * 2);
        assertEquals(length, OggVorbisDecoder.decode(encoded).samples().length);
        assertTrue(VorbisEncoder.encode(new float[SAMPLE_RATE * 10], SAMPLE_RATE, 6).length < 4096);
    }

    /**
     * Noise from a sharp attack stays well below the quiet sound playing before it.
     */
    @Test
    public void attacksKeepPreEchoLow() throws Exception {
        int length = SAMPLE_RATE * 2;
        int hit = 30000;
        float[] input = new float[length];
        var random = new Random(3);
        for (int index = 0; index < length; index++) {
            input[index] = (float) (0.05 * Math.sin(2 * Math.PI * 440 * index / SAMPLE_RATE));
            if (index >= hit) {
                input[index] += (float) (0.8 * (random.nextDouble() * 2 - 1) * Math.exp(-(index - hit) / 4000.0));
            }
        }

        float[] decoded = OggVorbisDecoder.decode(VorbisEncoder.encode(input, SAMPLE_RATE,
            VorbisEncoder.DEFAULT_QUALITY)).samples();
        double signal = 0;
        double noise = 0;
        for (int index = hit - 2048; index < hit; index++) {
            signal += input[index] * (double) input[index];
            // Error is low-passed below about 11 kHz: frequencies under the threshold of hearing are left out on
            // purpose.
            double error = 0;
            for (int tap = 0; tap < 4; tap++) {
                error += (decoded[index - tap] - input[index - tap]) / 4.0;
            }

            noise += error * error;
        }

        double preEcho = 10 * Math.log10(noise / signal);
        assertTrue(preEcho < -15, "pre-echo " + preEcho + " dB");
    }

    /**
     * Sounds below the threshold of hearing are not spent bits on, while louder ones at the same pitch are kept.
     */
    @Test
    public void inaudibleSoundsAreDropped() throws Exception {
        float[] quiet = new float[SAMPLE_RATE];
        float[] loud = new float[SAMPLE_RATE];
        for (int index = 0; index < quiet.length; index++) {
            double tone = Math.sin(2 * Math.PI * 18000 * index / SAMPLE_RATE);
            quiet[index] = (float) (0.0005 * tone);
            loud[index] = (float) (0.5 * tone);
        }

        float[] decodedQuiet = OggVorbisDecoder.decode(VorbisEncoder.encode(quiet, SAMPLE_RATE, 6)).samples();
        float[] decodedLoud = OggVorbisDecoder.decode(VorbisEncoder.encode(loud, SAMPLE_RATE, 6)).samples();
        assertTrue(peak(decodedQuiet) < 1e-4, "quiet peak " + peak(decodedQuiet));
        assertTrue(signalToNoise(loud, decodedLoud) > 15);
    }

    /**
     * The psychoacoustic formulas match their published shapes.
     */
    @Test
    public void psychoacousticModelFormulas() {
        assertEquals(8.5, PsychoacousticModel.bark(1000), 0.1);
        assertEquals(24, PsychoacousticModel.bark(15500), 0.5);
        assertTrue(PsychoacousticModel.hearingThresholdDecibels(3500) < 0);
        assertTrue(PsychoacousticModel.hearingThresholdDecibels(50) > 30);
        assertTrue(PsychoacousticModel.hearingThresholdDecibels(18000) > 80);
        assertEquals(0, PsychoacousticModel.spreadingDecibels(0), 0.05);
        assertTrue(PsychoacousticModel.spreadingDecibels(-1) < PsychoacousticModel.spreadingDecibels(1),
            "masking spreads further toward higher frequencies");
    }

    private static float peak(float[] samples) {
        float peak = 0;
        for (float sample : samples) {
            peak = Math.max(peak, Math.abs(sample));
        }

        return peak;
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
