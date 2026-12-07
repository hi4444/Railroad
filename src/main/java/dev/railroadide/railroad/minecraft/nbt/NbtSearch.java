package dev.railroadide.railroad.minecraft.nbt;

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
    public static List<NbtPath> find(NbtTag root, String query, boolean matchCase, int limit) {
        List<NbtPath> results = new ArrayList<>();
        if (query.isBlank() || limit <= 0)
            return results;

        String needle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        new Search(needle, matchCase, limit, results).visit(root, NbtPath.ROOT, null);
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
            case NbtTag.ByteTag value -> Byte.toString(value.value());
            case NbtTag.ShortTag value -> Short.toString(value.value());
            case NbtTag.IntTag value -> Integer.toString(value.value());
            case NbtTag.LongTag value -> Long.toString(value.value());
            case NbtTag.FloatTag value -> Float.toString(value.value());
            case NbtTag.DoubleTag value -> Double.toString(value.value());
            case NbtTag.StringTag value -> value.value();
            default -> "";
        };
    }

    private record Search(String needle, boolean matchCase, int limit, List<NbtPath> results) {
        private void visit(NbtTag tag, NbtPath path, String key) {
            if (results.size() >= limit)
                return;

            if ((key != null && contains(key)) || (!tag.isContainer() && contains(plainValue(tag)))) {
                results.add(path);
            }

            switch (tag) {
                case NbtTag.CompoundTag compound -> {
                    for (Map.Entry<String, NbtTag> entry : compound.entries().entrySet()) {
                        visit(entry.getValue(), path.child(entry.getKey()), entry.getKey());
                    }
                }

                case NbtTag.ListTag list -> {
                    for (int index = 0; index < list.elements().size(); index++) {
                        visit(list.elements().get(index), path.child(index), null);
                    }
                }

                case NbtTag.ByteArrayTag array -> {
                    byte[] values = array.values();
                    for (int index = 0; index < values.length && results.size() < limit; index++) {
                        if (contains(Byte.toString(values[index]))) {
                            results.add(path.child(index));
                        }
                    }
                }

                case NbtTag.IntArrayTag array -> {
                    int[] values = array.values();
                    for (int index = 0; index < values.length && results.size() < limit; index++) {
                        if (contains(Integer.toString(values[index]))) {
                            results.add(path.child(index));
                        }
                    }
                }

                case NbtTag.LongArrayTag array -> {
                    long[] values = array.values();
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
