package dev.railroadide.railroad.minecraft.music.vorbis;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Packs bits the way Vorbis reads them: each value is written least significant bit first, filling every byte from its
 * least significant bit upwards.
 */
public final class VorbisBitWriter {
    private byte[] buffer = new byte[512];
    private int bytePosition;
    private int bitPosition;

    /**
     * Writes the low bits of a value.
     *
     * @param value the value
     * @param bits the number of bits to write, 0 to 64
     */
    public void write(long value, int bits) {
        for (int index = 0; index < bits; index++) {
            if (bytePosition >= buffer.length) {
                buffer = Arrays.copyOf(buffer, buffer.length * 2);
            }

            if (((value >>> index) & 1) != 0) {
                buffer[bytePosition] |= (byte) (1 << bitPosition);
            }

            bitPosition++;
            if (bitPosition == 8) {
                bitPosition = 0;
                bytePosition++;
            }
        }
    }

    /**
     * Writes a Huffman codeword, its most significant bit first, as Vorbis decoders walk the code tree.
     *
     * @param codeword the codeword
     * @param length the codeword length in bits
     */
    public void writeCodeword(int codeword, int length) {
        for (int index = length - 1; index >= 0; index--) {
            write((codeword >>> index) & 1, 1);
        }
    }

    /**
     * Writes the bytes of a string, eight bits each.
     *
     * @param text the text
     */
    public void writeString(String text) {
        for (byte character : text.getBytes(StandardCharsets.UTF_8)) {
            write(character & 0xFF, 8);
        }
    }

    /**
     * Returns the number of bits written.
     *
     * @return the bit count
     */
    public long bitCount() {
        return bytePosition * 8L + bitPosition;
    }

    /**
     * Returns the packed bytes, with the last byte padded by zero bits.
     *
     * @return a copy of the packed bytes
     */
    public byte[] toByteArray() {
        return Arrays.copyOf(buffer, bytePosition + (bitPosition > 0 ? 1 : 0));
    }
}
