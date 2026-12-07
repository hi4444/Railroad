package dev.railroadide.railroad.minecraft.nbt;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Decodes uncompressed binary NBT. Malformed input fails with {@link NbtFormatException} instead of exhausting
 * memory or the stack.
 */
public final class NbtReader {
    /**
     * Deepest nesting accepted, matching Minecraft's own limit.
     */
    public static final int MAXIMUM_DEPTH = 512;

    private final ByteBuffer buffer;
    private final NbtByteOrder byteOrder;

    private NbtReader(byte[] data, int offset, NbtByteOrder byteOrder) {
        this.buffer = ByteBuffer.wrap(data, offset, data.length - offset).order(byteOrder.byteOrder());
        this.byteOrder = byteOrder;
    }

    /**
     * Reads the root tag at the start of uncompressed data, ignoring anything after it.
     *
     * @param data the uncompressed bytes
     * @param byteOrder the byte order of the data
     * @return the root name and value
     * @throws NbtFormatException if the data is not valid NBT
     */
    public static NamedTag read(byte[] data, NbtByteOrder byteOrder) throws NbtFormatException {
        return new NbtReader(data, 0, byteOrder).readRoot();
    }

    /**
     * Reads a root tag and requires that only zero padding follows it, which makes format detection reliable.
     *
     * @param data the uncompressed bytes
     * @param offset the index of the root tag's type byte
     * @param byteOrder the byte order of the data
     * @return the root name and value
     * @throws NbtFormatException if the data is not valid NBT or has trailing content
     */
    public static NamedTag readExactly(byte[] data, int offset, NbtByteOrder byteOrder) throws NbtFormatException {
        var reader = new NbtReader(data, offset, byteOrder);
        NamedTag root = reader.readRoot();
        while (reader.buffer.hasRemaining()) {
            if (reader.buffer.get() != 0)
                throw new NbtFormatException("Unexpected data after the root tag");
        }

        return root;
    }

    private NamedTag readRoot() throws NbtFormatException {
        try {
            NbtTagType type = NbtTagType.fromIdentifier(buffer.get());
            if (type == NbtTagType.END)
                throw new NbtFormatException("The data contains no root tag");

            String name = readString();
            return new NamedTag(name, readPayload(type, 0));
        } catch (BufferUnderflowException exception) {
            throw new NbtFormatException("Unexpected end of NBT data", exception);
        }
    }

    private NbtTag readPayload(NbtTagType type, int depth) throws NbtFormatException {
        if (depth > MAXIMUM_DEPTH)
            throw new NbtFormatException("NBT is nested deeper than " + MAXIMUM_DEPTH + " levels");

        return switch (type) {
            case END -> throw new NbtFormatException("An End tag cannot be used as a value");

            case BYTE -> new NbtTag.ByteTag(buffer.get());
            case SHORT -> new NbtTag.ShortTag(buffer.getShort());
            case INT -> new NbtTag.IntTag(buffer.getInt());
            case LONG -> new NbtTag.LongTag(buffer.getLong());
            case FLOAT -> new NbtTag.FloatTag(buffer.getFloat());
            case DOUBLE -> new NbtTag.DoubleTag(buffer.getDouble());
            case STRING -> new NbtTag.StringTag(readString());
            case BYTE_ARRAY -> {
                byte[] values = new byte[readLength(Byte.BYTES)];
                buffer.get(values);
                yield new NbtTag.ByteArrayTag(values);
            }

            case INT_ARRAY -> {
                int[] values = new int[readLength(Integer.BYTES)];
                buffer.asIntBuffer().get(values);
                buffer.position(buffer.position() + values.length * Integer.BYTES);
                yield new NbtTag.IntArrayTag(values);
            }

            case LONG_ARRAY -> {
                long[] values = new long[readLength(Long.BYTES)];
                buffer.asLongBuffer().get(values);
                buffer.position(buffer.position() + values.length * Long.BYTES);
                yield new NbtTag.LongArrayTag(values);
            }

            case LIST -> readList(depth);
            case COMPOUND -> readCompound(depth);
        };
    }

    private NbtTag.ListTag readList(int depth) throws NbtFormatException {
        NbtTagType elementType = NbtTagType.fromIdentifier(buffer.get());
        int count = readLength(minimumPayloadSize(elementType));
        if (elementType == NbtTagType.END && count > 0)
            throw new NbtFormatException("A list of End tags must be empty");

        List<NbtTag> elements = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            elements.add(readPayload(elementType, depth + 1));
        }

        return new NbtTag.ListTag(elementType, elements);
    }

    private NbtTag.CompoundTag readCompound(int depth) throws NbtFormatException {
        Map<String, NbtTag> entries = new LinkedHashMap<>();
        while (true) {
            NbtTagType type = NbtTagType.fromIdentifier(buffer.get());
            if (type == NbtTagType.END)
                return new NbtTag.CompoundTag(entries);

            String key = readString();
            entries.put(key, readPayload(type, depth + 1));
        }
    }

    private int readLength(int elementSize) throws NbtFormatException {
        int length = buffer.getInt();
        if (length < 0)
            throw new NbtFormatException("Negative NBT length " + length);

        if ((long) length * elementSize > buffer.remaining())
            throw new NbtFormatException("NBT length " + length + " exceeds the remaining data");

        return length;
    }

    private String readString() throws NbtFormatException {
        int length = Short.toUnsignedInt(buffer.getShort());
        if (length > buffer.remaining())
            throw new NbtFormatException("String length " + length + " exceeds the remaining data");

        byte[] bytes = new byte[length];
        buffer.get(bytes);
        return byteOrder == NbtByteOrder.BIG_ENDIAN
            ? ModifiedUtf8.decode(bytes)
            : new String(bytes, StandardCharsets.UTF_8);
    }

    private static int minimumPayloadSize(NbtTagType type) {
        return switch (type) {
            case END, BYTE, COMPOUND -> 1;
            case SHORT, STRING -> 2;
            case INT, FLOAT, BYTE_ARRAY, INT_ARRAY, LONG_ARRAY -> 4;
            case LONG, DOUBLE -> 8;
            case LIST -> 5;
        };
    }
}
