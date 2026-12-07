package dev.railroadide.railroad.ide.ui.nbt;

import dev.railroadide.railroad.minecraft.nbt.NbtPath;
import dev.railroadide.railroad.minecraft.nbt.NbtTag;
import org.jetbrains.annotations.Nullable;

/**
 * Value of one row in the NBT tree.
 *
 * @param kind what the row represents
 * @param name the key, index or label shown for the row
 * @param tag the tag of a {@link Kind#TAG} row, or the container of a {@link Kind#RANGE} row
 * @param path the path of the tag below its root, or of the container for a range
 * @param rootIndex the index of the root document the row belongs to
 * @param start the first element of a range
 * @param end the element after the last one of a range
 */
public record NbtNode(Kind kind, String name, @Nullable NbtTag tag, NbtPath path, int rootIndex, int start, int end) {
    /**
     * Creates a row for a tag.
     *
     * @param name the key or index label
     * @param tag the tag
     * @param path the path of the tag below its root
     * @param rootIndex the index of the owning root
     * @return the row value
     */
    public static NbtNode tag(String name, NbtTag tag, NbtPath path, int rootIndex) {
        return new NbtNode(Kind.TAG, name, tag, path, rootIndex, 0, 0);
    }

    /**
     * Creates a row grouping part of a large container.
     *
     * @param container the list, compound or array
     * @param path the path of the container
     * @param rootIndex the index of the owning root
     * @param start the first element
     * @param end the element after the last one
     * @return the row value
     */
    public static NbtNode range(NbtTag container, NbtPath path, int rootIndex, int start, int end) {
        return new NbtNode(Kind.RANGE, "[" + start + " – " + (end - 1) + "]", container, path, rootIndex, start, end);
    }

    /**
     * Creates a row for a region chunk that is decoded when expanded.
     *
     * @param label the chunk label
     * @param rootIndex the index of the chunk root
     * @return the row value
     */
    public static NbtNode chunk(String label, int rootIndex) {
        return new NbtNode(Kind.CHUNK, label, null, NbtPath.ROOT, rootIndex, 0, 0);
    }

    /**
     * Creates a row reporting a decoding failure.
     *
     * @param message the failure description
     * @param rootIndex the index of the failing root
     * @return the row value
     */
    public static NbtNode error(String message, int rootIndex) {
        return new NbtNode(Kind.ERROR, message, null, NbtPath.ROOT, rootIndex, 0, 0);
    }

    /**
     * Kinds of rows in the NBT tree.
     */
    public enum Kind {
        /**
         * A tag with its key or index.
         */
        TAG,
        /**
         * A slice of a container with many children.
         */
        RANGE,
        /**
         * A region chunk.
         */
        CHUNK,
        /**
         * A decoding failure.
         */
        ERROR
    }
}
