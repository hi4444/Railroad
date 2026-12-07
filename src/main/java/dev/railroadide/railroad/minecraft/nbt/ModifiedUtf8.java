package dev.railroadide.railroad.minecraft.nbt;

import java.io.ByteArrayOutputStream;

/**
 * Converts strings to and from the modified UTF-8 used by {@link java.io.DataInput}, Java Edition's string encoding.
 */
public final class ModifiedUtf8 {
    private ModifiedUtf8() {
    }

    /**
     * Decodes modified UTF-8 bytes.
     *
     * @param bytes the encoded bytes
     * @return the decoded text
     * @throws NbtFormatException if the bytes are not valid modified UTF-8
     */
    public static String decode(byte[] bytes) throws NbtFormatException {
        char[] characters = new char[bytes.length];
        int count = 0;
        int index = 0;
        while (index < bytes.length) {
            int first = bytes[index] & 0xFF;
            if (first < 0x80) {
                characters[count++] = (char) first;
                index++;
            } else if ((first & 0xE0) == 0xC0) {
                int second = continuation(bytes, index + 1);
                characters[count++] = (char) (((first & 0x1F) << 6) | second);
                index += 2;
            } else if ((first & 0xF0) == 0xE0) {
                int second = continuation(bytes, index + 1);
                int third = continuation(bytes, index + 2);
                characters[count++] = (char) (((first & 0x0F) << 12) | (second << 6) | third);
                index += 3;
            } else
                throw new NbtFormatException("Malformed modified UTF-8 string");

        }

        return new String(characters, 0, count);
    }

    /**
     * Encodes text as modified UTF-8: the null character takes two bytes and supplementary characters are
     * written as two three-byte surrogates.
     *
     * @param text the text to encode
     * @return the encoded bytes
     */
    public static byte[] encode(String text) {
        var output = new ByteArrayOutputStream(text.length());
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character >= 0x01 && character <= 0x7F) {
                output.write(character);
            } else if (character <= 0x7FF) {
                output.write(0xC0 | (character >> 6));
                output.write(0x80 | (character & 0x3F));
            } else {
                output.write(0xE0 | (character >> 12));
                output.write(0x80 | ((character >> 6) & 0x3F));
                output.write(0x80 | (character & 0x3F));
            }
        }

        return output.toByteArray();
    }

    private static int continuation(byte[] bytes, int index) throws NbtFormatException {
        if (index >= bytes.length || (bytes[index] & 0xC0) != 0x80)
            throw new NbtFormatException("Malformed modified UTF-8 string");

        return bytes[index] & 0x3F;
    }
}
