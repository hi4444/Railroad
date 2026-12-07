package dev.railroadide.railroad.minecraft.nbt;

import java.nio.ByteOrder;

/**
 * Byte order and string encoding of binary NBT.
 */
public enum NbtByteOrder {
    /**
     * Java Edition: big-endian numbers and modified UTF-8 strings.
     */
    BIG_ENDIAN("Java Edition (big-endian)", ByteOrder.BIG_ENDIAN),
    /**
     * Bedrock Edition: little-endian numbers and UTF-8 strings.
     */
    LITTLE_ENDIAN("Bedrock Edition (little-endian)", ByteOrder.LITTLE_ENDIAN);

    private final String displayName;
    private final ByteOrder byteOrder;

    NbtByteOrder(String displayName, ByteOrder byteOrder) {
        this.displayName = displayName;
        this.byteOrder = byteOrder;
    }

    /**
     * Returns the name shown for this byte order.
     *
     * @return the human-readable name
     */
    public String displayName() {
        return displayName;
    }

    /**
     * Returns the matching NIO byte order.
     *
     * @return the NIO byte order
     */
    public ByteOrder byteOrder() {
        return byteOrder;
    }
}
