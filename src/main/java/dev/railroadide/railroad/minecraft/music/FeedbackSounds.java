package dev.railroadide.railroad.minecraft.music;

/**
 * Short interface sounds played by the music sequencer while editing.
 */
public final class FeedbackSounds {
    private static final double POP_SECONDS = 0.07;
    private static final double POP_START_FREQUENCY = 1100;
    private static final double POP_END_FREQUENCY = 260;
    private static final double POP_GAIN = 0.35;

    private FeedbackSounds() {
    }

    /**
     * Renders a soft pop: a sine that falls quickly in pitch while it fades out.
     *
     * @param sampleRate the output sample rate
     * @return mono samples between -1 and 1
     */
    public static float[] pop(int sampleRate) {
        float[] samples = new float[(int) Math.ceil(POP_SECONDS * sampleRate)];
        double phase = 0;
        for (int index = 0; index < samples.length; index++) {
            double progress = (double) index / samples.length;
            double frequency = POP_END_FREQUENCY + (POP_START_FREQUENCY - POP_END_FREQUENCY) * Math.exp(-progress * 6);
            double attack = Math.min(1, index / (0.002 * sampleRate));
            double envelope = attack * Math.pow(1 - progress, 3);
            samples[index] = (float) (POP_GAIN * envelope * Math.sin(phase));
            phase += 2 * Math.PI * frequency / sampleRate;
        }

        return samples;
    }
}
