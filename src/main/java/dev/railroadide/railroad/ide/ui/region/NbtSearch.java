package dev.railroadide.railroad.ide.ui.region;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finds tags whose key or value contains a piece of text.
 */
public final class NbtSearch {
    private NbtSearch() {
    }

    /**
     * Searches a tag tree in document order. A tag matches when its compound key or its scalar value, written as it
     * appears in SNBT without suffix or quotes, contains the query. Array elements are matched individually.
     *
     * @param root the tag to search, including the tag itself
     * @param query the text to look for; blank queries match nothing
     * @param matchCase whether letter case must match
     * @param limit the most results to return
     * @return the paths of matching tags, relative to the root
     */
    public static List<NbtDataPath> find(NbtTag root, String query, boolean matchCase, int limit) {
        List<NbtDataPath> results = new ArrayList<>();
        if (query.isBlank() || limit <= 0)
            return results;

        String needle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        new Search(needle, matchCase, limit, results).visit(root, NbtDataPath.ROOT, null);
        return results;
    }

    /**
     * Writes a scalar value the way the search compares it: numbers without type suffix and strings without quotes.
     *
     * @param tag the scalar tag
     * @return the plain value text, or an empty string for containers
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

    private record Search(String needle, boolean matchCase, int limit, List<NbtDataPath> results) {
        private void visit(NbtTag tag, NbtDataPath path, String key) {
            if (results.size() >= limit)
                return;

            if ((key != null && contains(key)) || (!NbtTags.isContainer(tag) && contains(plainValue(tag)))) {
                results.add(path);
            }

            switch (tag) {
                case CompoundTag compound -> {
                    for (Map.Entry<String, NbtTag> entry : compound.entries().entrySet()) {
                        visit(entry.getValue(), path.child(entry.getKey()), entry.getKey());
                    }
                }

                case ListTag list -> {
                    for (int index = 0; index < list.entries().size(); index++) {
                        visit(list.entries().get(index), path.child(index), null);
                    }
                }

                case ByteArrayTag array -> {
                    byte[] values = array.value();
                    for (int index = 0; index < values.length && results.size() < limit; index++) {
                        if (contains(Byte.toString(values[index]))) {
                            results.add(path.child(index));
                        }
                    }
                }

                case IntArrayTag array -> {
                    int[] values = array.value();
                    for (int index = 0; index < values.length && results.size() < limit; index++) {
                        if (contains(Integer.toString(values[index]))) {
                            results.add(path.child(index));
                        }
                    }
                }

                case LongArrayTag array -> {
                    long[] values = array.value();
                    for (int index = 0; index < values.length && results.size() < limit; index++) {
                        if (contains(Long.toString(values[index]))) {
                            results.add(path.child(index));
                        }
                    }
                }

                default -> {
                }
            }
        }

        private boolean contains(String text) {
            return (matchCase ? text : text.toLowerCase(Locale.ROOT)).contains(needle);
        }
    }
}
