package dev.railroadide.railroad.minecraft.music;

import dev.railroadide.railroad.minecraft.music.vorbis.OggVorbisDecoder;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * Loads custom instrument sounds as mono samples at a chosen rate. Ogg Vorbis files are decoded with JOrbis; WAV, AIFF
 * and AU files go through Java Sound. Stereo sources are averaged to mono.
 */
public final class AudioSampleLoader {
    /**
     * File extensions that can be loaded, without the dot.
     */
    public static final Set<String> SUPPORTED_EXTENSIONS = Set.of("ogg", "wav", "aif", "aiff", "au");

    private AudioSampleLoader() {
    }

    /**
     * Loads a sound file.
     *
     * @param file the file
     * @param sampleRate the rate to convert to
     * @return mono samples between -1 and 1
     * @throws IOException if the file cannot be read or decoded
     */
    public static float[] load(Path file, int sampleRate) throws IOException {
        return load(Files.readAllBytes(file), file.getFileName().toString(), sampleRate);
    }

    /**
     * Decodes sound data.
     *
     * @param data the file contents
     * @param fileName the file name, whose extension tells the format
     * @param sampleRate the rate to convert to
     * @return mono samples between -1 and 1
     * @throws IOException if the data cannot be decoded
     */
    public static float[] load(byte[] data, String fileName, int sampleRate) throws IOException {
        String name = fileName.toLowerCase(Locale.ROOT);
        if (name.endsWith(".ogg")) {
            var decoded = OggVorbisDecoder.decode(data);
            return resample(decoded.samples(), decoded.sampleRate(), sampleRate);
        }

        try (AudioInputStream source = AudioSystem.getAudioInputStream(new ByteArrayInputStream(data))) {
            AudioFormat sourceFormat = source.getFormat();
            int channels = sourceFormat.getChannels();
            var pcmFormat = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, sourceFormat.getSampleRate(), 16,
                channels, channels * 2, sourceFormat.getSampleRate(), false);
            try (AudioInputStream pcm = AudioSystem.getAudioInputStream(pcmFormat, source)) {
                byte[] bytes = pcm.readAllBytes();
                int frames = bytes.length / (channels * 2);
                float[] mono = new float[frames];
                for (int frame = 0; frame < frames; frame++) {
                    int sum = 0;
                    for (int channel = 0; channel < channels; channel++) {
                        int offset = (frame * channels + channel) * 2;
                        sum += (short) ((bytes[offset] & 0xFF) | (bytes[offset + 1] << 8));
                    }

                    mono[frame] = sum / (32768f * channels);
                }

                return resample(mono, Math.round(sourceFormat.getSampleRate()), sampleRate);
            }
        } catch (UnsupportedAudioFileException | IllegalArgumentException exception) {
            throw new IOException("Unsupported sound file " + fileName
                + ". Use an .ogg, .wav, .aiff or .au file.", exception);
        }
    }

    /**
     * Changes the sample rate with linear interpolation.
     *
     * @param samples the samples
     * @param fromRate the current rate
     * @param toRate the wanted rate
     * @return the converted samples, or the same array when the rates match
     */
    public static float[] resample(float[] samples, int fromRate, int toRate) {
        if (fromRate == toRate || samples.length == 0)
            return samples;

        double step = (double) fromRate / toRate;
        int length = Math.max(1, (int) Math.round(samples.length / step));
        float[] output = new float[length];
        for (int index = 0; index < length; index++) {
            double position = index * step;
            int base = (int) position;
            double fraction = position - base;
            float first = samples[Math.min(base, samples.length - 1)];
            float second = samples[Math.min(base + 1, samples.length - 1)];
            output[index] = (float) (first + (second - first) * fraction);
        }

        return output;
    }
}
