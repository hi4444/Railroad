package dev.railroadide.railroad.minecraft.nbt;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * An immutable NBT value. Each tag type is a nested record so values can be matched exhaustively.
 */
public sealed interface NbtTag
    permits NbtTag.ByteTag, NbtTag.ShortTag, NbtTag.IntTag, NbtTag.LongTag, NbtTag.FloatTag, NbtTag.DoubleTag,
    NbtTag.ByteArrayTag, NbtTag.StringTag, NbtTag.ListTag, NbtTag.CompoundTag, NbtTag.IntArrayTag, NbtTag.LongArrayTag {
    /**
     * Returns the binary type of this tag.
     *
     * @return the tag type
     */
    NbtTagType type();

    /**
     * Returns the number of direct children of a list, compound or array tag.
     *
     * @return the child count, or zero for scalar tags
     */
    default int size() {
        return switch (this) {
            case ByteArrayTag tag -> tag.values().length;
            case IntArrayTag tag -> tag.values().length;
            case LongArrayTag tag -> tag.values().length;
            case ListTag tag -> tag.elements().size();
            case CompoundTag tag -> tag.entries().size();
            default -> 0;
        };
    }

    /**
     * Tells whether this tag contains other values.
     *
     * @return whether the tag is a list, compound or array
     */
    default boolean isContainer() {
        return switch (type()) {
            case BYTE_ARRAY, INT_ARRAY, LONG_ARRAY, LIST, COMPOUND -> true;
            default -> false;
        };
    }

    /**
     * Signed 8-bit integer tag.
     *
     * @param value the stored value
     */
    record ByteTag(byte value) implements NbtTag {
        @Override
        public NbtTagType type() {
            return NbtTagType.BYTE;
        }
    }

    /**
     * Signed 16-bit integer tag.
     *
     * @param value the stored value
     */
    record ShortTag(short value) implements NbtTag {
        @Override
        public NbtTagType type() {
            return NbtTagType.SHORT;
        }
    }

    /**
     * Signed 32-bit integer tag.
     *
     * @param value the stored value
     */
    record IntTag(int value) implements NbtTag {
        @Override
        public NbtTagType type() {
            return NbtTagType.INT;
        }
    }

    /**
     * Signed 64-bit integer tag.
     *
     * @param value the stored value
     */
    record LongTag(long value) implements NbtTag {
        @Override
        public NbtTagType type() {
            return NbtTagType.LONG;
        }
    }

    /**
     * 32-bit floating point tag.
     *
     * @param value the stored value
     */
    record FloatTag(float value) implements NbtTag {
        @Override
        public NbtTagType type() {
            return NbtTagType.FLOAT;
        }
    }

    /**
     * 64-bit floating point tag.
     *
     * @param value the stored value
     */
    record DoubleTag(double value) implements NbtTag {
        @Override
        public NbtTagType type() {
            return NbtTagType.DOUBLE;
        }
    }

    /**
     * String tag.
     *
     * @param value the stored text
     */
    record StringTag(String value) implements NbtTag {
        /**
         * Validates the stored text.
         *
         * @param value the stored text
         */
        public StringTag {
            Objects.requireNonNull(value, "value");
        }

        @Override
        public NbtTagType type() {
            return NbtTagType.STRING;
        }
    }

    /**
     * Byte array tag. The array is copied on construction and on access.
     *
     * @param values the stored bytes
     */
    record ByteArrayTag(byte[] values) implements NbtTag {
        /**
         * Copies the stored bytes.
         *
         * @param values the stored bytes
         */
        public ByteArrayTag {
            values = values.clone();
        }

        @Override
        public byte[] values() {
            return values.clone();
        }

        @Override
        public NbtTagType type() {
            return NbtTagType.BYTE_ARRAY;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ByteArrayTag tag && Arrays.equals(values, tag.values);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(values);
        }

        @Override
        public String toString() {
            return "ByteArrayTag" + Arrays.toString(values);
        }
    }

    /**
     * Int array tag. The array is copied on construction and on access.
     *
     * @param values the stored integers
     */
    record IntArrayTag(int[] values) implements NbtTag {
        /**
         * Copies the stored integers.
         *
         * @param values the stored integers
         */
        public IntArrayTag {
            values = values.clone();
        }

        @Override
        public int[] values() {
            return values.clone();
        }

        @Override
        public NbtTagType type() {
            return NbtTagType.INT_ARRAY;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof IntArrayTag tag && Arrays.equals(values, tag.values);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(values);
        }

        @Override
        public String toString() {
            return "IntArrayTag" + Arrays.toString(values);
        }
    }

    /**
     * Long array tag. The array is copied on construction and on access.
     *
     * @param values the stored longs
     */
    record LongArrayTag(long[] values) implements NbtTag {
        /**
         * Copies the stored longs.
         *
         * @param values the stored longs
         */
        public LongArrayTag {
            values = values.clone();
        }

        @Override
        public long[] values() {
            return values.clone();
        }

        @Override
        public NbtTagType type() {
            return NbtTagType.LONG_ARRAY;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof LongArrayTag tag && Arrays.equals(values, tag.values);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(values);
        }

        @Override
        public String toString() {
            return "LongArrayTag" + Arrays.toString(values);
        }
    }

    /**
     * List tag whose elements all share one type.
     *
     * @param elementType the type of every element, {@link NbtTagType#END} for an empty untyped list
     * @param elements the elements in order
     */
    record ListTag(NbtTagType elementType, List<NbtTag> elements) implements NbtTag {
        /**
         * Validates and copies the elements.
         *
         * @param elementType the type of every element
         * @param elements the elements in order
         */
        public ListTag {
            Objects.requireNonNull(elementType, "elementType");
            elements = List.copyOf(elements);
            if (elementType == NbtTagType.END && !elements.isEmpty())
                throw new IllegalArgumentException("A list of End tags must be empty");

            for (NbtTag element : elements) {
                if (element.type() != elementType)
                    throw new IllegalArgumentException("List of " + elementType.displayName() + " contains "
                        + element.type().displayName());
            }
        }

        /**
         * Creates a list typed after its first element, or an empty untyped list.
         *
         * @param elements the elements in order
         * @return the list tag
         */
        public static ListTag of(List<? extends NbtTag> elements) {
            NbtTagType elementType = elements.isEmpty() ? NbtTagType.END : elements.getFirst().type();
            return new ListTag(elementType, List.copyOf(elements));
        }

        @Override
        public NbtTagType type() {
            return NbtTagType.LIST;
        }
    }

    /**
     * Compound tag holding named entries in their stored order.
     *
     * @param entries the named entries
     */
    record CompoundTag(Map<String, NbtTag> entries) implements NbtTag {
        /**
         * Copies the entries while keeping their order.
         *
         * @param entries the named entries
         */
        public CompoundTag {
            Map<String, NbtTag> copy = new LinkedHashMap<>();
            entries.forEach((key, value) -> copy.put(Objects.requireNonNull(key), Objects.requireNonNull(value)));
            entries = Collections.unmodifiableMap(copy);
        }

        /**
         * Returns the entry stored under a key.
         *
         * @param key the entry name
         * @return the entry, or null when absent
         */
        public NbtTag get(String key) {
            return entries.get(key);
        }

        @Override
        public NbtTagType type() {
            return NbtTagType.COMPOUND;
        }
    }
}
