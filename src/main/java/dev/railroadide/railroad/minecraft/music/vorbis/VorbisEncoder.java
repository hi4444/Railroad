package dev.railroadide.railroad.minecraft.music.vorbis;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;

/**
 * Encodes mono audio as Ogg Vorbis, the format Minecraft plays, in pure Java.
 *
 * <p>
 * The encoder keeps the Vorbis feature set small: one mode with 2048-sample blocks, a floor of type 1 with fixed
 * points that follows the spectral envelope, and type 1 residue coded in two cascaded passes with fixed Huffman
 * codebooks. The floor sets the quantization step for each frequency, so quality trades against size by placing the
 * floor further below the envelope.
 * </p>
 */
public final class VorbisEncoder {
    /**
     * Samples in one block.
     */
    public static final int BLOCK_SIZE = 2048;
    /**
     * The lowest quality setting.
     */
    public static final int MINIMUM_QUALITY = 0;
    /**
     * The highest quality setting.
     */
    public static final int MAXIMUM_QUALITY = 10;
    /**
     * The quality used when none is chosen.
     */
    public static final int DEFAULT_QUALITY = 6;
    /**
     * The vendor string written in the comment header.
     */
    public static final String VENDOR = "Railroad IDE Vorbis encoder";

    private static final int HALF_BLOCK = BLOCK_SIZE / 2;
    private static final int FLOOR_MULTIPLIER = 2;
    private static final int FLOOR_RANGE = 128;
    private static final int FLOOR_RANGE_BITS = 10;
    private static final int FLOOR_CLASS_DIMENSIONS = 5;
    private static final int[] FLOOR_POINTS = {
        0, HALF_BLOCK, 2, 4, 6, 8, 12, 16, 20, 24, 32, 40, 48, 64, 80, 96, 128, 160, 192, 256, 320, 384, 448, 512, 640,
        768, 896
    };

    private static final int PARTITION_SIZE = 16;
    private static final int PARTITIONS = HALF_BLOCK / PARTITION_SIZE;
    private static final int COARSE_STEP = 9;
    private static final int COARSE_LIMIT = 15;
    private static final int FINE_LIMIT = 5;
    private static final double MINIMUM_FLOOR = 3e-5;
    private static final double[] FLOOR_TABLE = createFloorTable();
    private static final int[] SORTED_POINTS = sortedPointOrder();
    private static final int[][] NEIGHBORS = neighbors();

    private final VorbisCodebook floorBook;
    private final VorbisCodebook classBook;
    private final VorbisCodebook coarseBook;
    private final VorbisCodebook fineBook;
    private final double[] window = new double[BLOCK_SIZE];
    private final ModifiedDiscreteCosineTransform transform = new ModifiedDiscreteCosineTransform(BLOCK_SIZE);
    private final double floorRatio;

    /**
     * Creates an encoder.
     *
     * @param quality the quality, {@value #MINIMUM_QUALITY} to {@value #MAXIMUM_QUALITY}; higher is larger and
     *            cleaner
     */
    public VorbisEncoder(int quality) {
        int clamped = Math.clamp(quality, MINIMUM_QUALITY, MAXIMUM_QUALITY);
        this.floorRatio = 1.0 / (6 + 4 * clamped);
        double[] floorWeights = new double[FLOOR_RANGE];
        for (int value = 0; value < FLOOR_RANGE; value++) {
            floorWeights[value] = 1 / Math.pow(1 + value, 1.5);
        }

        this.floorBook = VorbisCodebook.scalar(floorWeights);
        this.classBook = VorbisCodebook.scalar(new double[]{0.45, 0.35, 0.2});

        this.coarseBook = VorbisCodebook.lattice(1, -COARSE_LIMIT * COARSE_STEP, COARSE_STEP,
            laplacianWeights(COARSE_LIMIT, 0.45));
        this.fineBook = VorbisCodebook.lattice(2, -FINE_LIMIT, 1, laplacianWeights(FINE_LIMIT, 0.8));
        for (int index = 0; index < BLOCK_SIZE; index++) {
            double inner = Math.sin(Math.PI * (index + 0.5) / BLOCK_SIZE);
            window[index] = Math.sin(Math.PI / 2 * inner * inner);
        }
    }

    /**
     * Encodes mono samples into a complete Ogg Vorbis file.
     *
     * @param samples the samples, between -1 and 1
     * @param sampleRate the sample rate in hertz
     * @param quality the quality, {@value #MINIMUM_QUALITY} to {@value #MAXIMUM_QUALITY}
     * @return the file bytes
     */
    public static byte[] encode(float[] samples, int sampleRate, int quality) {
        var output = new ByteArrayOutputStream(samples.length / 4 + 8192);
        try {
            new VorbisEncoder(quality).encode(samples, sampleRate, output);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        return output.toByteArray();
    }

    /**
     * Encodes mono samples into a complete Ogg Vorbis stream.
     *
     * @param samples the samples, between -1 and 1
     * @param sampleRate the sample rate in hertz
     * @param output where the stream is written
     * @throws IOException if writing fails
     */
    public void encode(float[] samples, int sampleRate, OutputStream output) throws IOException {
        if (sampleRate <= 0)
            throw new IllegalArgumentException("Invalid sample rate " + sampleRate);

        var pages = new OggPageWriter(output, Arrays.hashCode(samples) ^ sampleRate);
        pages.writePacket(identificationHeader(sampleRate), 0, true, false);
        pages.writePacket(commentHeader(), 0, false, false);
        pages.writePacket(setupHeader(), 0, true, false);

        int lastBlock = Math.max(1, (samples.length + HALF_BLOCK - 1) / HALF_BLOCK);
        double[] block = new double[BLOCK_SIZE];
        double[] coefficients = new double[HALF_BLOCK];
        double scale = 2.0 / HALF_BLOCK;
        for (int blockIndex = 0; blockIndex <= lastBlock; blockIndex++) {
            int start = (blockIndex - 1) * HALF_BLOCK;
            for (int index = 0; index < BLOCK_SIZE; index++) {
                int position = start + index;
                double sample = position >= 0 && position < samples.length ? samples[position] : 0;
                block[index] = sample * window[index];
            }

            transform.forward(block, coefficients);
            for (int index = 0; index < HALF_BLOCK; index++) {
                coefficients[index] *= scale;
            }

            boolean last = blockIndex == lastBlock;
            long granule = last ? samples.length : (long) blockIndex * HALF_BLOCK;
            // Ending the first audio page early gives decoders a granule position to align the start of the stream
            // with.
            pages.writePacket(audioPacket(coefficients), granule, blockIndex == 1, last);
        }
    }

    private byte[] identificationHeader(int sampleRate) {
        var writer = new VorbisBitWriter();
        writer.write(1, 8);
        writer.writeString("vorbis");
        writer.write(0, 32);
        writer.write(1, 8);
        writer.write(sampleRate, 32);
        writer.write(0, 32);
        writer.write(0, 32);
        writer.write(0, 32);
        writer.write(8, 4);
        writer.write(Integer.numberOfTrailingZeros(BLOCK_SIZE), 4);
        writer.write(1, 1);
        return writer.toByteArray();
    }

    private byte[] commentHeader() {
        var writer = new VorbisBitWriter();
        writer.write(3, 8);
        writer.writeString("vorbis");
        writer.write(VENDOR.length(), 32);
        writer.writeString(VENDOR);
        writer.write(0, 32);
        writer.write(1, 1);
        return writer.toByteArray();
    }

    private byte[] setupHeader() {
        var writer = new VorbisBitWriter();
        writer.write(5, 8);
        writer.writeString("vorbis");

        writer.write(4 - 1, 8);
        floorBook.writeHeader(writer);
        classBook.writeHeader(writer);
        coarseBook.writeHeader(writer);
        fineBook.writeHeader(writer);

        writer.write(0, 6);
        writer.write(0, 16);

        writer.write(0, 6);
        writer.write(1, 16);
        int partitions = (FLOOR_POINTS.length - 2) / FLOOR_CLASS_DIMENSIONS;
        writer.write(partitions, 5);
        for (int partition = 0; partition < partitions; partition++) {
            writer.write(0, 4);
        }

        writer.write(FLOOR_CLASS_DIMENSIONS - 1, 3);
        writer.write(0, 2);
        writer.write(1, 8);
        writer.write(FLOOR_MULTIPLIER - 1, 2);
        writer.write(FLOOR_RANGE_BITS, 4);
        for (int point = 2; point < FLOOR_POINTS.length; point++) {
            writer.write(FLOOR_POINTS[point], FLOOR_RANGE_BITS);
        }

        writer.write(0, 6);
        writer.write(1, 16);
        writer.write(0, 24);
        writer.write(HALF_BLOCK, 24);
        writer.write(PARTITION_SIZE - 1, 24);
        writer.write(3 - 1, 6);
        writer.write(1, 8);
        int[] cascades = {0b00, 0b10, 0b11};

        for (int cascade : cascades) {
            writer.write(cascade, 3);
            writer.write(0, 1);
        }

        writer.write(3, 8);
        writer.write(2, 8);
        writer.write(3, 8);

        writer.write(0, 6);
        writer.write(0, 16);
        writer.write(0, 1);
        writer.write(0, 1);
        writer.write(0, 2);
        writer.write(0, 8);
        writer.write(0, 8);
        writer.write(0, 8);

        writer.write(0, 6);
        writer.write(1, 1);
        writer.write(0, 16);
        writer.write(0, 16);
        writer.write(0, 8);

        writer.write(1, 1);
        return writer.toByteArray();
    }

    private byte[] audioPacket(double[] coefficients) {
        var writer = new VorbisBitWriter();
        writer.write(0, 1);
        writer.write(1, 1);
        writer.write(1, 1);

        double peak = 0;
        for (double coefficient : coefficients) {
            peak = Math.max(peak, Math.abs(coefficient));
        }

        if (peak < MINIMUM_FLOOR / 2) {
            writer.write(0, 1);
            return writer.toByteArray();
        }

        int[] coded = new int[FLOOR_POINTS.length];
        int[] finalValues = new int[FLOOR_POINTS.length];
        boolean[] vertices = new boolean[FLOOR_POINTS.length];
        chooseFloor(coefficients, coded, finalValues, vertices);
        writer.write(1, 1);
        writer.write(coded[0], 7);
        writer.write(coded[1], 7);
        for (int point = 2; point < FLOOR_POINTS.length; point++) {
            floorBook.writeEntry(writer, coded[point]);
        }

        double[] floor = renderFloor(finalValues, vertices);
        int[] classes = new int[PARTITIONS];
        int[] coarse = new int[HALF_BLOCK];
        int[] fine = new int[HALF_BLOCK];
        quantize(coefficients, floor, classes, coarse, fine);
        for (int partition = 0; partition < PARTITIONS; partition++) {
            classBook.writeEntry(writer, classes[partition]);
            if (classes[partition] != 2)
                continue;

            for (int index = partition * PARTITION_SIZE; index < (partition + 1) * PARTITION_SIZE; index++) {
                coarseBook.writeEntry(writer, coarseBook.entryFor(coarse[index]));
            }
        }

        for (int partition = 0; partition < PARTITIONS; partition++) {
            if (classes[partition] == 0)
                continue;

            for (int index = partition * PARTITION_SIZE; index < (partition + 1) * PARTITION_SIZE; index += 2) {
                fineBook.writeEntry(writer, fineBook.entryFor(fine[index], fine[index + 1]));
            }
        }

        return writer.toByteArray();
    }

    private void chooseFloor(double[] coefficients, int[] coded, int[] finalValues, boolean[] vertices) {
        int[] desired = new int[FLOOR_POINTS.length];
        for (int sortedIndex = 0; sortedIndex < SORTED_POINTS.length; sortedIndex++) {
            int point = SORTED_POINTS[sortedIndex];
            // Each point covers the bins up to both neighboring points, so a peak between two points lies under
            // both ends of the floor segment drawn across it.
            int from = sortedIndex == 0 ? 0 : FLOOR_POINTS[SORTED_POINTS[sortedIndex - 1]];
            int to = sortedIndex == SORTED_POINTS.length - 1
                ? HALF_BLOCK
                : FLOOR_POINTS[SORTED_POINTS[sortedIndex + 1]] + 1;
            double envelope = 0;
            for (int index = from; index < Math.min(to, HALF_BLOCK); index++) {
                envelope = Math.max(envelope, Math.abs(coefficients[index]));
            }

            desired[point] = floorValueFor(Math.max(envelope * floorRatio, MINIMUM_FLOOR));
        }

        coded[0] = desired[0];
        coded[1] = desired[1];
        finalValues[0] = desired[0];
        finalValues[1] = desired[1];
        vertices[0] = true;
        vertices[1] = true;
        for (int point = 2; point < FLOOR_POINTS.length; point++) {
            int low = NEIGHBORS[point][0];
            int high = NEIGHBORS[point][1];
            int predicted = renderPoint(FLOOR_POINTS[low], finalValues[low], FLOOR_POINTS[high], finalValues[high],
                FLOOR_POINTS[point]);
            int best = 0;
            int bestValue = predicted;
            if (Math.abs(predicted - desired[point]) > 1) {
                for (int candidate = 1; candidate < FLOOR_RANGE; candidate++) {
                    int value = decodeFloorValue(predicted, candidate);
                    if (Math.abs(value - desired[point]) < Math.abs(bestValue - desired[point])) {
                        best = candidate;
                        bestValue = value;
                    }
                }
            }

            coded[point] = best;
            finalValues[point] = bestValue;
            if (best != 0) {
                vertices[low] = true;
                vertices[high] = true;
                vertices[point] = true;
            }
        }
    }

    private void quantize(double[] coefficients, double[] floor, int[] classes, int[] coarse, int[] fine) {
        for (int partition = 0; partition < PARTITIONS; partition++) {
            int start = partition * PARTITION_SIZE;
            double largest = 0;
            for (int index = start; index < start + PARTITION_SIZE; index++) {
                largest = Math.max(largest, Math.abs(coefficients[index] / floor[index]));
            }

            if (largest < 0.5) {
                classes[partition] = 0;
                continue;
            }

            boolean needsCoarse = largest >= FINE_LIMIT + 0.5;
            classes[partition] = needsCoarse ? 2 : 1;
            for (int index = start; index < start + PARTITION_SIZE; index++) {
                double target = coefficients[index] / floor[index];
                int coarseValue = 0;
                if (needsCoarse) {
                    int steps = (int) Math.clamp(Math.round(target / COARSE_STEP), -COARSE_LIMIT, COARSE_LIMIT);
                    coarseValue = steps * COARSE_STEP;
                }

                coarse[index] = coarseValue;
                fine[index] = (int) Math.clamp(Math.round(target - coarseValue), -FINE_LIMIT, FINE_LIMIT);
            }
        }
    }

    private static double[] renderFloor(int[] finalValues, boolean[] vertices) {
        int[] levels = new int[HALF_BLOCK];
        int lowX = 0;
        int lowY = finalValues[SORTED_POINTS[0]] * FLOOR_MULTIPLIER;
        for (int sortedIndex = 1; sortedIndex < SORTED_POINTS.length; sortedIndex++) {
            int point = SORTED_POINTS[sortedIndex];
            if (!vertices[point])
                continue;

            int highX = FLOOR_POINTS[point];
            int highY = finalValues[point] * FLOOR_MULTIPLIER;
            renderLine(lowX, lowY, highX, highY, levels);
            lowX = highX;
            lowY = highY;
        }

        double[] floor = new double[HALF_BLOCK];
        for (int index = 0; index < HALF_BLOCK; index++) {
            floor[index] = FLOOR_TABLE[levels[index]];
        }

        return floor;
    }

    private static void renderLine(int x0, int y0, int x1, int y1, int[] levels) {
        int deltaY = y1 - y0;
        int deltaX = x1 - x0;
        int base = deltaY / deltaX;
        int step = deltaY < 0 ? base - 1 : base + 1;
        int remainder = Math.abs(deltaY) - Math.abs(base) * deltaX;
        int error = 0;
        int y = y0;
        if (x0 < levels.length) {
            levels[x0] = y;
        }

        for (int x = x0 + 1; x < Math.min(x1, levels.length); x++) {
            error += remainder;
            if (error >= deltaX) {
                error -= deltaX;
                y += step;
            } else {
                y += base;
            }

            levels[x] = y;
        }
    }

    private static int renderPoint(int x0, int y0, int x1, int y1, int x) {
        int deltaY = y1 - y0;
        int offset = Math.abs(deltaY) * (x - x0) / (x1 - x0);
        return deltaY < 0 ? y0 - offset : y0 + offset;
    }

    private static int decodeFloorValue(int predicted, int coded) {
        int highRoom = FLOOR_RANGE - predicted;
        int lowRoom = predicted;
        int room = highRoom < lowRoom ? highRoom * 2 : lowRoom * 2;
        if (coded >= room)
            return highRoom > lowRoom ? coded - lowRoom + predicted : predicted - coded + highRoom - 1;

        return (coded & 1) != 0 ? predicted - (coded + 1) / 2 : predicted + coded / 2;
    }

    private static int floorValueFor(double amplitude) {
        double index = Math.log(amplitude / FLOOR_TABLE[0]) / Math.log(FLOOR_TABLE[1] / FLOOR_TABLE[0]);
        return (int) Math.clamp(Math.round(index / FLOOR_MULTIPLIER), 0, FLOOR_RANGE - 1);
    }

    private static double[] laplacianWeights(int limit, double falloff) {
        double[] weights = new double[limit * 2 + 1];
        for (int index = 0; index < weights.length; index++) {
            weights[index] = Math.exp(-falloff * Math.abs(index - limit));
        }

        return weights;
    }

    private static double[] createFloorTable() {
        // The Vorbis floor 1 table is geometric, from 1.0649863e-07 at index 0 to 1.0 at index 255.
        double[] table = new double[256];
        double ratio = Math.log(1.0 / 1.0649863e-07) / 255;
        for (int index = 0; index < 256; index++) {
            table[index] = Math.exp((index - 255) * ratio);
        }

        return table;
    }

    private static int[] sortedPointOrder() {
        Integer[] order = new Integer[FLOOR_POINTS.length];
        for (int index = 0; index < order.length; index++) {
            order[index] = index;
        }

        Arrays.sort(order, (first, second) -> Integer.compare(FLOOR_POINTS[first], FLOOR_POINTS[second]));
        return Arrays.stream(order).mapToInt(Integer::intValue).toArray();
    }

    private static int[][] neighbors() {
        int[][] result = new int[FLOOR_POINTS.length][2];
        for (int point = 2; point < FLOOR_POINTS.length; point++) {
            int low = 0;
            int high = 1;
            for (int other = 0; other < point; other++) {
                int x = FLOOR_POINTS[other];
                if (x < FLOOR_POINTS[point] && x > FLOOR_POINTS[low]) {
                    low = other;
                }

                if (x > FLOOR_POINTS[point] && x < FLOOR_POINTS[high]) {
                    high = other;
                }
            }

            result[point] = new int[]{low, high};
        }

        return result;
    }
}
