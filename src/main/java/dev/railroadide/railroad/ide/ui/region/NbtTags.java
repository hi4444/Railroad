package dev.railroadide.railroad.ide.ui.region;

import dev.railroadide.railroad.minecraft.nbt.snbt.SnbtFormat;
import dev.railroadide.railroad.minecraft.nbt.tag.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ByteArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ByteTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.CompoundTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.DoubleTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.FloatTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ListTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.LongArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.LongTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ShortTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.StringTag;
import dev.railroadide.railroad.minecraft.nbt.tag.type.NbtTagType;
import dev.railroadide.railroad.minecraft.nbt.tag.type.NbtTagTypeRegistry;
import org.jetbrains.annotations.Nullable;

/**
 * Reads NBT tags the way the region viewer shows them: their type, how many children they hold and their SNBT text.
 */
public final class NbtTags {
    private NbtTags() {
    }

    /**
     * Returns the type of a tag.
     *
     * @param tag the tag
     * @return its type
     */
    public static NbtTagType type(NbtTag tag) {
        return switch (tag) {
            case ByteTag _ -> NbtTagType.BYTE;
            case ShortTag _ -> NbtTagType.SHORT;
            case IntTag _ -> NbtTagType.INT;
            case LongTag _ -> NbtTagType.LONG;
            case FloatTag _ -> NbtTagType.FLOAT;
            case DoubleTag _ -> NbtTagType.DOUBLE;
            case StringTag _ -> NbtTagType.STRING;
            case ByteArrayTag _ -> NbtTagType.BYTE_ARRAY;
            case IntArrayTag _ -> NbtTagType.INT_ARRAY;
            case LongArrayTag _ -> NbtTagType.LONG_ARRAY;
            case ListTag _ -> NbtTagType.LIST;
            case CompoundTag _ -> NbtTagType.COMPOUND;
            default -> NbtTagType.END;
        };
    }

    /**
     * Returns the localized name of a tag's type, such as {@code Compound}.
     *
     * @param tag the tag
     * @return the type name
     */
    public static String displayName(NbtTag tag) {
        return displayName(type(tag));
    }

    /**
     * Returns the localized name of a tag type, such as {@code Compound}.
     *
     * @param type the type
     * @return the type name
     */
    public static String displayName(NbtTagType type) {
        return NbtTagTypeRegistry.findByType(type).displayName();
    }

    /**
     * Returns the type of the elements of a list.
     *
     * @param list the list
     * @return the element type, or {@link NbtTagType#END} for an empty list
     */
    public static NbtTagType elementType(ListTag list) {
        for (NbtTagType type : NbtTagType.values()) {
            if (type.getId() == list.tagId())
                return type;
        }

        return NbtTagType.END;
    }

    /**
     * Returns how many children a tag holds.
     *
     * @param tag the tag
     * @return the number of entries or elements, or zero for a single value
     */
    public static int size(NbtTag tag) {
        return switch (tag) {
            case CompoundTag compound -> compound.entries().size();
            case ListTag list -> list.entries().size();
            case ByteArrayTag array -> array.value().length;
            case IntArrayTag array -> array.value().length;
            case LongArrayTag array -> array.value().length;
            default -> 0;
        };
    }

    /**
     * Tells whether a tag holds other tags or values.
     *
     * @param tag the tag
     * @return true for compounds, lists and arrays
     */
    public static boolean isContainer(NbtTag tag) {
        return tag instanceof CompoundTag || tag instanceof ListTag || tag instanceof ByteArrayTag
            || tag instanceof IntArrayTag || tag instanceof LongArrayTag;
    }

    /**
     * Returns an element of a list or array.
     *
     * @param container the list or array
     * @param index the element position
     * @return the element, or null when the container has no element there
     */
    public static @Nullable NbtTag element(NbtTag container, int index) {
        if (index < 0 || index >= size(container))
            return null;

        return switch (container) {
            case ListTag list -> list.entries().get(index);
            case ByteArrayTag array -> new ByteTag(array.value()[index]);
            case IntArrayTag array -> new IntTag(array.value()[index]);
            case LongArrayTag array -> new LongTag(array.value()[index]);
            default -> null;
        };
    }

    /**
     * Returns the text of a single value, without SNBT quoting or suffixes.
     *
     * @param tag the tag
     * @return the value as text, or an empty string for containers
     */
    public static String plainValue(NbtTag tag) {
        return switch (tag) {
            case ByteTag value -> Byte.toString(value.value());
            case ShortTag value -> Short.toString(value.value());
            case IntTag value -> Integer.toString(value.value());
            case LongTag value -> Long.toString(value.value());
            case FloatTag value -> Float.toString(value.value());
            case DoubleTag value -> Double.toString(value.value());
            case StringTag value -> value.value();
            default -> "";
        };
    }

    /**
     * Writes a tag as SNBT, cut short when it is very long.
     *
     * @param tag the tag
     * @param pretty whether to spread containers over indented lines
     * @param limit the most characters to return
     * @return the SNBT text, ending in an ellipsis when it was cut short
     */
    public static String snbt(NbtTag tag, boolean pretty, int limit) {
        var builder = new StringBuilder();
        tag.writeSnbt(builder, 0, new SnbtFormat(pretty));
        if (builder.length() <= limit)
            return builder.toString();

        return builder.substring(0, Math.max(0, limit)) + "…";
    }
}
