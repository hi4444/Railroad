package dev.railroadide.railroad.minecraft.nbt;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Encodes tags as uncompressed binary NBT.
 */
public final class NbtWriter {
    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private final NbtByteOrder byteOrder;
    private final ByteBuffer scratch;

    private NbtWriter(NbtByteOrder byteOrder) {
        this.byteOrder = byteOrder;
        this.scratch = ByteBuffer.allocate(Long.BYTES).order(byteOrder.byteOrder());
    }

    /**
     * Encodes a named root tag.
     *
     * @param root the root name and value
     * @param byteOrder the byte order to write
     * @return the uncompressed bytes
     */
    public static byte[] write(NamedTag root, NbtByteOrder byteOrder) {
        var writer = new NbtWriter(byteOrder);
        writer.output.write(root.tag().type().identifier());
        writer.writeString(root.name());
        writer.writePayload(root.tag());
        return writer.output.toByteArray();
    }

    private void writePayload(NbtTag tag) {
        switch (tag) {
            case NbtTag.ByteTag byteTag -> output.write(byteTag.value());
            case NbtTag.ShortTag shortTag -> writeNumber(scratch.clear().putShort(shortTag.value()));
            case NbtTag.IntTag intTag -> writeInt(intTag.value());
            case NbtTag.LongTag longTag -> writeLong(longTag.value());
            case NbtTag.FloatTag floatTag -> writeNumber(scratch.clear().putFloat(floatTag.value()));
            case NbtTag.DoubleTag doubleTag -> writeNumber(scratch.clear().putDouble(doubleTag.value()));
            case NbtTag.StringTag stringTag -> writeString(stringTag.value());
            case NbtTag.ByteArrayTag arrayTag -> {
                byte[] values = arrayTag.values();
                writeInt(values.length);
                output.writeBytes(values);
            }

            case NbtTag.IntArrayTag arrayTag -> {
                int[] values = arrayTag.values();
                writeInt(values.length);
                for (int value : values) {
                    writeInt(value);
                }
            }

            case NbtTag.LongArrayTag arrayTag -> {
                long[] values = arrayTag.values();
                writeInt(values.length);
                for (long value : values) {
                    writeLong(value);
                }
            }

            case NbtTag.ListTag listTag -> {
                output.write(listTag.elementType().identifier());
                writeInt(listTag.elements().size());
                listTag.elements().forEach(this::writePayload);
            }

            case NbtTag.CompoundTag compoundTag -> {
                for (Map.Entry<String, NbtTag> entry : compoundTag.entries().entrySet()) {
                    output.write(entry.getValue().type().identifier());
                    writeString(entry.getKey());
                    writePayload(entry.getValue());
                }

                output.write(NbtTagType.END.identifier());
            }
        }
    }

    private void writeInt(int value) {
        writeNumber(scratch.clear().putInt(value));
    }

    private void writeLong(long value) {
        writeNumber(scratch.clear().putLong(value));
    }

    private void writeNumber(ByteBuffer filled) {
        output.write(filled.array(), 0, filled.position());
    }

    private void writeString(String text) {
        byte[] bytes = byteOrder == NbtByteOrder.BIG_ENDIAN
            ? ModifiedUtf8.encode(text)
            : text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 0xFFFF)
            throw new IllegalArgumentException("NBT strings are limited to 65535 encoded bytes");

        writeNumber(scratch.clear().putShort((short) bytes.length));
        output.writeBytes(bytes);
    }
}
