package dev.railroadide.railroad.minecraft.music.vorbis;

import java.util.PriorityQueue;
import java.util.Queue;

/**
 * A Vorbis codebook: Huffman codewords for a set of entries and, for vector books, the values each entry stands for.
 * Vector books use lookup type 1, a lattice of evenly spaced integer values in every dimension.
 */
public final class VorbisCodebook {
    /**
     * The longest codeword a Vorbis codebook allows.
     */
    public static final int MAXIMUM_CODEWORD_LENGTH = 32;

    private final int dimensions;
    private final int[] lengths;
    private final int[] codewords;
    private final int lookupValues;
    private final int minimum;
    private final int delta;

    private VorbisCodebook(int dimensions, int[] lengths, int lookupValues, int minimum, int delta) {
        this.dimensions = dimensions;
        this.lengths = lengths;
        this.codewords = assignCodewords(lengths);
        this.lookupValues = lookupValues;
        this.minimum = minimum;
        this.delta = delta;
    }

    /**
     * Creates a scalar book with no value lookup, used for floor values and residue classes.
     *
     * @param weights how likely each entry is; at least two entries
     * @return the codebook
     */
    public static VorbisCodebook scalar(double[] weights) {
        return new VorbisCodebook(1, huffmanLengths(weights), 0, 0, 0);
    }

    /**
     * Creates a vector book whose entries are every combination of {@code values} evenly spaced integers in each of
     * {@code dimensions} positions. Dimension zero varies fastest.
     *
     * @param dimensions the vector length
     * @param minimum the smallest value
     * @param delta the spacing between values
     * @param valueWeights how likely each value is in one position; its length is the number of values
     * @return the codebook
     */
    public static VorbisCodebook lattice(int dimensions, int minimum, int delta, double[] valueWeights) {
        int values = valueWeights.length;
        int entries = (int) Math.pow(values, dimensions);
        double[] weights = new double[entries];
        for (int entry = 0; entry < entries; entry++) {
            double weight = 1;
            int remaining = entry;
            for (int dimension = 0; dimension < dimensions; dimension++) {
                weight *= valueWeights[remaining % values];
                remaining /= values;
            }

            weights[entry] = weight;
        }

        return new VorbisCodebook(dimensions, huffmanLengths(weights), values, minimum, delta);
    }

    /**
     * Computes Huffman code lengths. Very unlikely entries are treated as slightly more likely so that no codeword
     * grows past {@value #MAXIMUM_CODEWORD_LENGTH} bits. The result always describes a complete code tree, which
     * Vorbis decoders require.
     *
     * @param weights how likely each entry is; at least two entries
     * @return the codeword length of every entry
     */
    public static int[] huffmanLengths(double[] weights) {
        if (weights.length < 2)
            throw new IllegalArgumentException("A codebook needs at least two entries");

        double largest = 0;
        for (double weight : weights) {
            largest = Math.max(largest, weight);
        }

        int count = weights.length;
        double[] nodeWeights = new double[count * 2];
        int[] parents = new int[count * 2];
        Queue<Integer> queue = new PriorityQueue<>((first, second) -> {
            int compared = Double.compare(nodeWeights[first], nodeWeights[second]);
            return compared != 0 ? compared : Integer.compare(first, second);
        });

        for (int index = 0; index < count; index++) {
            nodeWeights[index] = Math.max(weights[index], largest * 1e-6);
            queue.add(index);
        }

        int next = count;
        while (queue.size() > 1) {
            int first = queue.poll();
            int second = queue.poll();
            nodeWeights[next] = nodeWeights[first] + nodeWeights[second];
            parents[first] = next;
            parents[second] = next;
            queue.add(next++);
        }

        int root = next - 1;
        int[] lengths = new int[count];
        for (int index = 0; index < count; index++) {
            int length = 0;
            for (int node = index; node != root; node = parents[node]) {
                length++;
            }

            if (length > MAXIMUM_CODEWORD_LENGTH)
                throw new IllegalArgumentException("The weights are too uneven for a Vorbis codebook");

            lengths[index] = length;
        }

        return lengths;
    }

    /**
     * Assigns codewords the way Vorbis decoders do: each entry, in order, takes the lowest unused codeword of its
     * length.
     *
     * @param lengths the codeword length of every entry
     * @return the codewords, most significant bit first
     */
    public static int[] assignCodewords(int[] lengths) {
        long[] marker = new long[MAXIMUM_CODEWORD_LENGTH + 1];
        int[] codewords = new int[lengths.length];
        for (int index = 0; index < lengths.length; index++) {
            int length = lengths[index];
            long entry = marker[length];
            if (length < MAXIMUM_CODEWORD_LENGTH && (entry >>> length) != 0)
                throw new IllegalArgumentException("The code lengths are over-specified");

            codewords[index] = (int) entry;
            for (int depth = length; depth > 0; depth--) {
                if ((marker[depth] & 1) != 0) {
                    marker[depth] = depth == 1 ? marker[1] + 1 : marker[depth - 1] << 1;
                    break;
                }

                marker[depth]++;
            }

            for (int depth = length + 1; depth <= MAXIMUM_CODEWORD_LENGTH; depth++) {
                if ((marker[depth] >>> 1) != entry)
                    break;

                entry = marker[depth];
                marker[depth] = marker[depth - 1] << 1;
            }
        }

        return codewords;
    }

    /**
     * Packs a whole number in the Vorbis floating-point format used by codebook headers.
     *
     * @param value the number, smaller than 2^21 in magnitude
     * @return the packed 32 bits
     */
    public static long packFloat(int value) {
        if (Math.abs(value) >= 1 << 21)
            throw new IllegalArgumentException("Value out of range: " + value);

        long packed = Math.abs(value) | (788L << 21);
        return value < 0 ? packed | 0x80000000L : packed;
    }

    /**
     * Returns the number of bits needed to hold a value, as the Vorbis {@code ilog} function defines it.
     *
     * @param value the value
     * @return the bit count, zero for zero and negative values
     */
    public static int bitsFor(long value) {
        return value <= 0 ? 0 : 64 - Long.numberOfLeadingZeros(value);
    }

    /**
     * Returns the number of entries.
     *
     * @return the entry count
     */
    public int entries() {
        return lengths.length;
    }

    /**
     * Returns the number of values each entry stands for.
     *
     * @return the dimensions
     */
    public int dimensions() {
        return dimensions;
    }

    /**
     * Returns the codeword length of an entry.
     *
     * @param entry the entry
     * @return the length in bits
     */
    public int lengthOf(int entry) {
        return lengths[entry];
    }

    /**
     * Returns the entry of a vector book that stands for the given values.
     *
     * @param values the values, one per dimension, each on the lattice
     * @return the entry
     */
    public int entryFor(int... values) {
        int entry = 0;
        int scale = 1;
        for (int dimension = 0; dimension < dimensions; dimension++) {
            int position = (values[dimension] - minimum) / delta;
            if (position < 0 || position >= lookupValues || position * delta + minimum != values[dimension])
                throw new IllegalArgumentException("Value " + values[dimension] + " is not in the codebook");

            entry += position * scale;
            scale *= lookupValues;
        }

        return entry;
    }

    /**
     * Writes the codebook header.
     *
     * @param writer the destination
     */
    public void writeHeader(VorbisBitWriter writer) {
        writer.write(0x564342, 24);
        writer.write(dimensions, 16);
        writer.write(lengths.length, 24);
        writer.write(0, 1);
        writer.write(0, 1);
        for (int length : lengths) {
            writer.write(length - 1, 5);
        }

        if (lookupValues == 0) {
            writer.write(0, 4);
            return;
        }

        int valueBits = bitsFor(lookupValues - 1);
        writer.write(1, 4);
        writer.write(packFloat(minimum), 32);
        writer.write(packFloat(delta), 32);
        writer.write(valueBits - 1, 4);
        writer.write(0, 1);
        for (int index = 0; index < lookupValues; index++) {
            writer.write(index, valueBits);
        }
    }

    /**
     * Writes the codeword of an entry.
     *
     * @param writer the destination
     * @param entry the entry
     */
    public void writeEntry(VorbisBitWriter writer, int entry) {
        writer.writeCodeword(codewords[entry], lengths[entry]);
    }
}
