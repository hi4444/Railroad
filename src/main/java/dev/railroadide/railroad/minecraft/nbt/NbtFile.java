package dev.railroadide.railroad.minecraft.nbt;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * A decoded NBT file together with the encoding it was stored in.
 *
 * @param root the root name and value
 * @param compression the compression the file used
 * @param byteOrder the byte order the file used
 * @param bedrockHeader whether the data started with Bedrock's eight-byte version and length header
 */
public record NbtFile(NamedTag root, NbtCompression compression, NbtByteOrder byteOrder, boolean bedrockHeader) {
    private static final int BEDROCK_HEADER_LENGTH = 8;

    /**
     * Validates the components.
     *
     * @param root the root name and value
     * @param compression the compression the file used
     * @param byteOrder the byte order the file used
     * @param bedrockHeader whether a Bedrock header preceded the data
     */
    public NbtFile {
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(compression, "compression");
        Objects.requireNonNull(byteOrder, "byteOrder");
    }

    /**
     * Reads a file, detecting its compression, byte order and any Bedrock header.
     *
     * @param path the file to read
     * @return the decoded file
     * @throws IOException if the file cannot be read or is not NBT
     */
    public static NbtFile read(Path path) throws IOException {
        return read(Files.readAllBytes(path));
    }

    /**
     * Decodes stored bytes, detecting their compression, byte order and any Bedrock header.
     *
     * @param stored the bytes as stored on disk
     * @return the decoded file
     * @throws NbtFormatException if the bytes are not NBT in any supported encoding
     */
    public static NbtFile read(byte[] stored) throws NbtFormatException {
        NbtCompression compression = NbtCompression.detect(stored);
        byte[] data = compression.decompress(stored);
        if (hasBedrockHeader(data)) {
            try {
                NamedTag root = NbtReader.readExactly(data, BEDROCK_HEADER_LENGTH, NbtByteOrder.LITTLE_ENDIAN);
                return new NbtFile(root, compression, NbtByteOrder.LITTLE_ENDIAN, true);
            } catch (NbtFormatException _) {
                // Fall through: the header match was a coincidence.
            }
        }

        NbtFormatException bigEndianFailure;
        try {
            return new NbtFile(NbtReader.readExactly(data, 0, NbtByteOrder.BIG_ENDIAN), compression,
                NbtByteOrder.BIG_ENDIAN, false);
        } catch (NbtFormatException exception) {
            bigEndianFailure = exception;
        }

        try {
            return new NbtFile(NbtReader.readExactly(data, 0, NbtByteOrder.LITTLE_ENDIAN), compression,
                NbtByteOrder.LITTLE_ENDIAN, false);
        } catch (NbtFormatException _) {
            throw bigEndianFailure;
        }
    }

    private static boolean hasBedrockHeader(byte[] data) {
        if (data.length <= BEDROCK_HEADER_LENGTH)
            return false;

        int declaredLength = ByteBuffer.wrap(data, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        return declaredLength == data.length - BEDROCK_HEADER_LENGTH
            && data[BEDROCK_HEADER_LENGTH] == NbtTagType.COMPOUND.identifier();
    }
}
