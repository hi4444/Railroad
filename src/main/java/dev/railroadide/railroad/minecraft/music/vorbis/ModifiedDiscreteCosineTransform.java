package dev.railroadide.railroad.minecraft.music.vorbis;

/**
 * The forward modified discrete cosine transform used by Vorbis, computed through a type IV discrete cosine transform
 * and a complex fast Fourier transform. For {@code n} inputs it produces {@code n / 2} coefficients
 * {@code X[k] = sum(x[i] * cos(2 * pi / n * (i + 1/2 + n/4) * (k + 1/2)))}, without any scaling.
 */
public final class ModifiedDiscreteCosineTransform {
    private final int size;
    private final int half;
    private final int quarter;
    private final double[] twiddleReal;
    private final double[] twiddleImaginary;
    private final double[] fftCosine;
    private final double[] fftSine;
    private final int[] bitReversal;
    private final double[] folded;
    private final double[] real;
    private final double[] imaginary;

    /**
     * Creates a transform for blocks of the given size.
     *
     * @param size the number of input samples, a power of two of at least 16
     */
    public ModifiedDiscreteCosineTransform(int size) {
        if (size < 16 || Integer.bitCount(size) != 1)
            throw new IllegalArgumentException("The size must be a power of two of at least 16: " + size);

        this.size = size;
        this.half = size / 2;
        this.quarter = size / 4;
        this.twiddleReal = new double[quarter];
        this.twiddleImaginary = new double[quarter];
        for (int index = 0; index < quarter; index++) {
            double angle = -Math.PI * (8 * index + 1) / (8.0 * half);
            twiddleReal[index] = Math.cos(angle);
            twiddleImaginary[index] = Math.sin(angle);
        }

        this.fftCosine = new double[quarter / 2];
        this.fftSine = new double[quarter / 2];
        for (int index = 0; index < quarter / 2; index++) {
            fftCosine[index] = Math.cos(-2 * Math.PI * index / quarter);
            fftSine[index] = Math.sin(-2 * Math.PI * index / quarter);
        }

        int bits = Integer.numberOfTrailingZeros(quarter);
        this.bitReversal = new int[quarter];
        for (int index = 0; index < quarter; index++) {
            bitReversal[index] = Integer.reverse(index) >>> (32 - bits);
        }

        this.folded = new double[half];
        this.real = new double[quarter];
        this.imaginary = new double[quarter];
    }

    /**
     * Transforms one block. Not thread-safe: each thread needs its own instance.
     *
     * @param input {@code size} samples
     * @param output receives {@code size / 2} coefficients
     */
    public void forward(double[] input, double[] output) {
        if (input.length < size || output.length < half)
            throw new IllegalArgumentException("Buffers too small for a block of " + size);

        // The MDCT of the quarters (a, b, c, d) equals the DCT-IV of (-c reversed - d, a - b reversed).
        for (int index = 0; index < quarter; index++) {
            folded[index] = -input[3 * quarter - 1 - index] - input[3 * quarter + index];
            folded[quarter + index] = input[index] - input[half - 1 - index];
        }

        for (int index = 0; index < quarter; index++) {
            double first = folded[2 * index];
            double second = folded[half - 1 - 2 * index];
            int target = bitReversal[index];
            real[target] = first * twiddleReal[index] - second * twiddleImaginary[index];
            imaginary[target] = first * twiddleImaginary[index] + second * twiddleReal[index];
        }

        fourierTransform();
        for (int index = 0; index < quarter; index++) {
            double resultReal = real[index] * twiddleReal[index] - imaginary[index] * twiddleImaginary[index];
            double resultImaginary = real[index] * twiddleImaginary[index] + imaginary[index] * twiddleReal[index];
            output[2 * index] = resultReal;
            output[half - 1 - 2 * index] = -resultImaginary;
        }
    }

    /**
     * Returns the number of input samples in a block.
     *
     * @return the block size
     */
    public int size() {
        return size;
    }

    private void fourierTransform() {
        for (int length = 2; length <= quarter; length *= 2) {
            int step = quarter / length;
            int halfLength = length / 2;
            for (int start = 0; start < quarter; start += length) {
                for (int offset = 0; offset < halfLength; offset++) {
                    double cosine = fftCosine[offset * step];
                    double sine = fftSine[offset * step];
                    int top = start + offset;
                    int bottom = top + halfLength;
                    double bottomReal = real[bottom] * cosine - imaginary[bottom] * sine;
                    double bottomImaginary = real[bottom] * sine + imaginary[bottom] * cosine;
                    real[bottom] = real[top] - bottomReal;
                    imaginary[bottom] = imaginary[top] - bottomImaginary;
                    real[top] += bottomReal;
                    imaginary[top] += bottomImaginary;
                }
            }
        }
    }
}
