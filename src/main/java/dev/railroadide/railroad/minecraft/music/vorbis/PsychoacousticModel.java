package dev.railroadide.railroad.minecraft.music.vorbis;

import java.util.Arrays;

/**
 * Estimates how much quantization noise each frequency of a block can hide. Energy is grouped into critical bands on
 * the Bark scale and spread to neighboring bands with the Schroeder spreading function; the masked level sits a
 * quality-dependent number of decibels below the spread energy. Noise never needs to be quieter than the absolute
 * threshold of hearing.
 */
public final class PsychoacousticModel {
    /**
     * The loudness, in dB SPL, assumed for a full-scale sine wave when comparing with the threshold of hearing.
     */
    public static final double FULL_SCALE_SPL = 96;

    private final int bins;
    private final int[] bandOf;
    private final int[] bandWidths;
    private final double[][] spreading;
    private final double[] hearingThreshold;
    private final double maskingRatio;
    private final double[] bandEnergy;
    private final double[] bandNoise;

    /**
     * Creates a model for blocks of MDCT coefficients.
     *
     * @param sampleRate the sample rate in hertz
     * @param bins the number of coefficients in a block
     * @param maskingOffsetDecibels how far below the spread energy noise must stay; larger is cleaner
     * @param fullScaleCoefficient the coefficient magnitude a full-scale sine produces
     */
    public PsychoacousticModel(int sampleRate, int bins, double maskingOffsetDecibels, double fullScaleCoefficient) {
        this.bins = bins;
        this.bandOf = new int[bins];
        this.hearingThreshold = new double[bins];
        int bands = 0;
        for (int bin = 0; bin < bins; bin++) {
            double frequency = (bin + 0.5) * sampleRate / (2.0 * bins);
            bandOf[bin] = (int) Math.floor(bark(frequency));
            bands = Math.max(bands, bandOf[bin] + 1);
            double amplitude = fullScaleCoefficient * Math.pow(10, (hearingThresholdDecibels(frequency)
                - FULL_SCALE_SPL) / 20);
            hearingThreshold[bin] = amplitude * amplitude;
        }

        this.bandWidths = new int[bands];
        for (int bin = 0; bin < bins; bin++) {
            bandWidths[bandOf[bin]]++;
        }

        this.spreading = new double[bands][bands];
        for (int maskee = 0; maskee < bands; maskee++) {
            for (int masker = 0; masker < bands; masker++) {
                spreading[maskee][masker] = Math.pow(10, spreadingDecibels(maskee - masker) / 10);
            }
        }

        this.maskingRatio = Math.pow(10, -maskingOffsetDecibels / 10);
        this.bandEnergy = new double[bands];
        this.bandNoise = new double[bands];
    }

    /**
     * Converts a frequency to the Bark scale (Zwicker and Terhardt).
     *
     * @param frequency the frequency in hertz
     * @return the critical band rate in Bark
     */
    public static double bark(double frequency) {
        return 13 * Math.atan(0.00076 * frequency) + 3.5 * Math.atan(Math.pow(frequency / 7500, 2));
    }

    /**
     * Returns the absolute threshold of hearing (Terhardt's approximation).
     *
     * @param frequency the frequency in hertz
     * @return the quietest audible level in dB SPL
     */
    public static double hearingThresholdDecibels(double frequency) {
        double kilohertz = Math.max(frequency, 20) / 1000;
        return 3.64 * Math.pow(kilohertz, -0.8) - 6.5 * Math.exp(-0.6 * Math.pow(kilohertz - 3.3, 2))
            + 1e-3 * Math.pow(kilohertz, 4);
    }

    /**
     * Returns how much a masker attenuates at a distance in Bark (Schroeder's spreading function).
     *
     * @param distance the maskee's band minus the masker's band
     * @return the attenuation in decibels, zero or negative
     */
    public static double spreadingDecibels(double distance) {
        double shifted = distance + 0.474;
        return 15.81 + 7.5 * shifted - 17.5 * Math.sqrt(1 + shifted * shifted);
    }

    /**
     * Computes the noise power each coefficient can carry without being heard. Not thread-safe.
     *
     * @param coefficients the block's coefficients
     * @param extraOffsetDecibels how much further below the masked level to stay, such as for blocks with a sharp
     *            attack where noise would spread ahead of it
     * @param allowed receives the allowed noise power for each coefficient
     */
    public void allowedNoise(double[] coefficients, double extraOffsetDecibels, double[] allowed) {
        Arrays.fill(bandEnergy, 0);
        for (int bin = 0; bin < bins; bin++) {
            bandEnergy[bandOf[bin]] += coefficients[bin] * coefficients[bin];
        }

        int bands = bandEnergy.length;
        double ratio = maskingRatio * Math.pow(10, -extraOffsetDecibels / 10);
        for (int maskee = 0; maskee < bands; maskee++) {
            double spread = 0;
            for (int masker = 0; masker < bands; masker++) {
                spread += bandEnergy[masker] * spreading[maskee][masker];
            }

            bandNoise[maskee] = spread * ratio / bandWidths[maskee];
        }

        for (int bin = 0; bin < bins; bin++) {
            allowed[bin] = Math.max(bandNoise[bandOf[bin]], hearingThreshold[bin]);
        }
    }
}
