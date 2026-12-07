package dev.railroadide.railroad.minecraft.music;

import java.util.Random;

/**
 * Built-in instruments synthesized in mono at render time, so songs need no bundled sound files.
 */
public enum SynthVoice {
    /**
     * Electric piano: two-operator FM with a decaying modulation index.
     */
    ELECTRIC_PIANO("Electric Piano", false, 0.004, 1.2, 0.25, 0.25),
    /**
     * Plucked string using Karplus-Strong synthesis.
     */
    PLUCK("Pluck", false, 0.001, 0.0, 1.0, 0.12),
    /**
     * Bell: inharmonic FM with a long decay.
     */
    BELL("Bell", false, 0.002, 2.5, 0.0, 0.6),
    /**
     * Organ: additive sine harmonics with sustain.
     */
    ORGAN("Organ", false, 0.01, 0.1, 0.9, 0.08),
    /**
     * Pure sine wave.
     */
    SINE("Sine", false, 0.005, 0.1, 0.8, 0.1),
    /**
     * Triangle wave.
     */
    TRIANGLE("Triangle", false, 0.005, 0.1, 0.8, 0.1),
    /**
     * Square wave, the classic chiptune lead.
     */
    SQUARE("Square", false, 0.003, 0.1, 0.7, 0.06),
    /**
     * Sawtooth wave.
     */
    SAWTOOTH("Sawtooth", false, 0.003, 0.1, 0.7, 0.06),
    /**
     * Bass: square wave with a sine sub-octave.
     */
    BASS("Synth Bass", false, 0.003, 0.3, 0.6, 0.06),
    /**
     * Kick drum: a sine sweeping down in pitch. Ignores the note's pitch.
     */
    KICK("Kick Drum", true, 0.001, 0.35, 0.0, 0.05),
    /**
     * Snare drum: noise burst over a short tone. Ignores the note's pitch.
     */
    SNARE("Snare Drum", true, 0.001, 0.2, 0.0, 0.05),
    /**
     * Closed hi-hat: short, bright noise. Ignores the note's pitch.
     */
    HI_HAT("Hi-Hat", true, 0.001, 0.06, 0.0, 0.03);

    private final String displayName;
    private final boolean percussion;
    private final double attackSeconds;
    private final double decaySeconds;
    private final double sustainLevel;
    private final double releaseSeconds;

    SynthVoice(
        String displayName,
        boolean percussion,
        double attackSeconds,
        double decaySeconds,
        double sustainLevel,
        double releaseSeconds
    ) {
        this.displayName = displayName;
        this.percussion = percussion;
        this.attackSeconds = attackSeconds;
        this.decaySeconds = decaySeconds;
        this.sustainLevel = sustainLevel;
        this.releaseSeconds = releaseSeconds;
    }

    /**
     * Returns the name shown for this voice.
     *
     * @return the human-readable name
     */
    public String displayName() {
        return displayName;
    }

    /**
     * Tells whether the voice is a drum that ignores pitch.
     *
     * @return whether the voice is percussion
     */
    public boolean isPercussion() {
        return percussion;
    }

    /**
     * Renders one note.
     *
     * @param pitch the MIDI note number, 69 for A4
     * @param durationSeconds how long the note is held
     * @param sampleRate the output sample rate
     * @return mono samples between -1 and 1, including the release after the note ends
     */
    public float[] render(int pitch, double durationSeconds, int sampleRate) {
        double held = percussion ? decaySeconds : Math.max(durationSeconds, attackSeconds);
        int length = (int) Math.ceil((held + releaseSeconds) * sampleRate);
        float[] output = new float[Math.max(1, length)];
        double frequency = 440.0 * Math.pow(2.0, (pitch - 69) / 12.0);
        if (this == PLUCK) {
            renderPluck(output, frequency, sampleRate, pitch);
        } else {
            var random = new Random(pitch * 31L + ordinal());
            double phase = 0;
            double modulatorPhase = 0;
            for (int index = 0; index < output.length; index++) {
                double time = (double) index / sampleRate;
                double value = oscillator(time, phase, modulatorPhase, random);

                output[index] = (float) (value * envelope(time, held));
                phase += 2 * Math.PI * frequency / sampleRate;
                modulatorPhase += 2 * Math.PI * frequency / sampleRate;
            }
        }

        return output;
    }

    private double oscillator(double time, double phase, double modulatorPhase, Random random) {
        return switch (this) {
            case ELECTRIC_PIANO -> Math.sin(phase + 1.5 * Math.exp(-time * 4) * Math.sin(modulatorPhase));
            case BELL -> Math.sin(phase + 3.0 * Math.exp(-time * 2) * Math.sin(modulatorPhase * 3.5));
            case ORGAN ->
                (Math.sin(phase) + 0.5 * Math.sin(phase * 2) + 0.25 * Math.sin(phase * 3) + 0.125 * Math.sin(phase * 4))
                    / 1.875;
            case PLUCK, SINE -> Math.sin(phase);
            case TRIANGLE -> 2 / Math.PI * Math.asin(Math.sin(phase));
            case SQUARE -> Math.sin(phase) >= 0 ? 0.6 : -0.6;
            case SAWTOOTH -> 0.6 * (((phase / (2 * Math.PI)) % 1.0) * 2 - 1);
            case BASS -> 0.5 * (Math.sin(phase) >= 0 ? 1 : -1) * 0.6 + 0.5 * Math.sin(phase / 2);
            case KICK -> Math.sin(2 * Math.PI * (45 * time + 90 / 25.0 * (1 - Math.exp(-25 * time))));
            case SNARE -> 0.7 * (random.nextDouble() * 2 - 1) + 0.3 * Math.sin(2 * Math.PI * 185 * time);
            case HI_HAT -> highPassNoise(random);
        };
    }

    private double envelope(double time, double held) {
        double level;
        if (time < attackSeconds) {
            level = time / attackSeconds;
        } else if (time < attackSeconds + decaySeconds) {
            level = 1 - (1 - sustainLevel) * (time - attackSeconds) / decaySeconds;
        } else {
            level = sustainLevel;
        }

        if (percussion) {
            level = Math.max(0, 1 - time / (decaySeconds + releaseSeconds));
        }

        if (!percussion && time > held) {
            level *= Math.max(0, 1 - (time - held) / releaseSeconds);
        }

        return level;
    }

    private void renderPluck(float[] output, double frequency, int sampleRate, int pitch) {
        int period = Math.max(2, (int) Math.round(sampleRate / frequency));
        double[] buffer = new double[period];
        var random = new Random(pitch);
        for (int index = 0; index < period; index++) {
            buffer[index] = random.nextDouble() * 2 - 1;
        }

        int releaseStart = output.length - (int) (releaseSeconds * sampleRate);
        for (int index = 0; index < output.length; index++) {
            int position = index % period;
            int next = (position + 1) % period;
            double value = buffer[position];
            buffer[position] = 0.996 * 0.5 * (buffer[position] + buffer[next]);
            double fade = index < releaseStart
                ? 1
                : Math.max(0, 1 - (double) (index - releaseStart)
                    / (output.length - releaseStart));
            output[index] = (float) (value * 0.8 * fade);
        }
    }

    private static double highPassNoise(Random random) {
        return (random.nextDouble() * 2 - 1) * 0.5;
    }
}
