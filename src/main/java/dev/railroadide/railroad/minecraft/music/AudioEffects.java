package dev.railroadide.railroad.minecraft.music;

import java.util.Arrays;

/**
 * Applies an instrument's {@link SequencerSong.Effects} to its mono samples.
 */
public final class AudioEffects {
    private static final double ECHO_STEPS = 3;
    private static final double ECHO_FEEDBACK = 0.45;
    private static final int ECHO_REPEATS = 8;
    private static final double REVERB_TAIL_SECONDS = 2.5;
    private static final int[] COMB_DELAYS = {1116, 1188, 1277, 1356};

    private static final int[] ALLPASS_DELAYS = {556, 441};

    private static final double COMB_FEEDBACK = 0.84;
    private static final double COMB_DAMPING = 0.2;
    private static final double ALLPASS_FEEDBACK = 0.5;
    private static final double MINIMUM_CUTOFF = 200;
    private static final double CUTOFF_RANGE = 100;
    private static final float SILENCE = 1e-4f;

    private AudioEffects() {
    }

    /**
     * Applies the effects, returning a longer array when echoes or reverb ring on past the end.
     *
     * @param samples mono samples, left unchanged
     * @param effects the effects to apply
     * @param secondsPerStep the length of one step, which sets the echo time
     * @param sampleRate the sample rate
     * @return the processed samples, or the same array when no effect is active
     */
    public static float[] apply(float[] samples, SequencerSong.Effects effects, double secondsPerStep, int sampleRate) {
        if (effects.isNone() || samples.length == 0)
            return samples;

        int echoDelay = Math.max(1, (int) Math.round(ECHO_STEPS * secondsPerStep * sampleRate));
        int tail = (effects.echo() > 0 ? echoDelay * ECHO_REPEATS : 0)
            + (effects.reverb() > 0 ? (int) (REVERB_TAIL_SECONDS * sampleRate) : 0);
        float[] output = Arrays.copyOf(samples, samples.length + tail);
        if (effects.drive() > 0) {
            drive(output, effects.drive() / 100.0);
        }

        if (effects.brightness() < 100) {
            lowPass(output, MINIMUM_CUTOFF * Math.pow(CUTOFF_RANGE, effects.brightness() / 100.0), sampleRate);
        }

        if (effects.echo() > 0) {
            echo(output, echoDelay, effects.echo() / 100.0 * 0.6);
        }

        if (effects.reverb() > 0) {
            reverb(output, effects.reverb() / 100.0 * 0.35, sampleRate);
        }

        return trimSilence(output, samples.length);
    }

    private static void drive(float[] samples, double amount) {
        double gain = 1 + amount * 9;
        double normalize = Math.tanh(gain);
        for (int index = 0; index < samples.length; index++) {
            samples[index] = (float) (Math.tanh(samples[index] * gain) / normalize);
        }
    }

    private static void lowPass(float[] samples, double cutoff, int sampleRate) {
        double coefficient = 1 - Math.exp(-2 * Math.PI * cutoff / sampleRate);
        for (int pass = 0; pass < 2; pass++) {
            double state = 0;
            for (int index = 0; index < samples.length; index++) {
                state += coefficient * (samples[index] - state);
                samples[index] = (float) state;
            }
        }
    }

    private static void echo(float[] samples, int delay, double wet) {
        float[] line = new float[samples.length];
        for (int index = 0; index < samples.length; index++) {
            float delayed = index >= delay ? line[index - delay] : 0;
            line[index] = (float) (samples[index] + ECHO_FEEDBACK * delayed);
            samples[index] += (float) (wet * delayed);
        }
    }

    private static void reverb(float[] samples, double wet, int sampleRate) {
        double scale = sampleRate / 44100.0;
        float[] room = new float[samples.length];
        for (int delay : COMB_DELAYS) {
            comb(samples, room, Math.max(1, (int) (delay * scale)));
        }

        for (int delay : ALLPASS_DELAYS) {
            allPass(room, Math.max(1, (int) (delay * scale)));
        }

        for (int index = 0; index < samples.length; index++) {
            samples[index] += (float) (wet * room[index] / COMB_DELAYS.length);
        }
    }

    private static void comb(float[] input, float[] output, int delay) {
        float[] buffer = new float[delay];
        double filtered = 0;
        int position = 0;
        for (int index = 0; index < input.length; index++) {
            float delayed = buffer[position];
            filtered = delayed * (1 - COMB_DAMPING) + filtered * COMB_DAMPING;
            buffer[position] = (float) (input[index] + filtered * COMB_FEEDBACK);
            output[index] += delayed;
            position = (position + 1) % delay;
        }
    }

    private static void allPass(float[] samples, int delay) {
        float[] buffer = new float[delay];
        int position = 0;
        for (int index = 0; index < samples.length; index++) {
            float delayed = buffer[position];
            float input = samples[index];
            buffer[position] = (float) (input + delayed * ALLPASS_FEEDBACK);
            samples[index] = (float) (delayed - input);
            position = (position + 1) % delay;
        }
    }

    private static float[] trimSilence(float[] samples, int minimumLength) {
        int end = samples.length;
        while (end > minimumLength && Math.abs(samples[end - 1]) < SILENCE) {
            end--;
        }

        return end == samples.length ? samples : Arrays.copyOf(samples, end);
    }
}
