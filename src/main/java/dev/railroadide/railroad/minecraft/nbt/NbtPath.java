package dev.railroadide.railroad.minecraft.nbt;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Location of a tag below a root tag, written in the NBT path syntax used by {@code /data}, such as
 * {@code Inventory[0].tag.display.Name}.
 *
 * @param segments the steps from the root, outermost first
 */
public record NbtPath(List<Segment> segments) {
    /**
     * The path of the root tag itself.
     */
    public static final NbtPath ROOT = new NbtPath(List.of());

    /**
     * Copies the segments.
     *
     * @param segments the steps from the root
     */
    public NbtPath {
        segments = List.copyOf(segments);
    }

    /**
     * Extends this path into a compound entry.
     *
     * @param key the entry name
     * @return the longer path
     */
    public NbtPath child(String key) {
        return append(new Segment.Key(key));
    }

    /**
     * Extends this path into a list or array element.
     *
     * @param index the element index
     * @return the longer path
     */
    public NbtPath child(int index) {
        return append(new Segment.Index(index));
    }

    /**
     * Follows this path from a root tag.
     *
     * @param root the tag the path starts at
     * @return the tag at the path, or empty when the path does not exist; array elements resolve to scalar tags
     */
    public Optional<NbtTag> resolve(NbtTag root) {
        NbtTag current = root;
        for (Segment segment : segments) {
            NbtTag parent = current;
            current = switch (segment) {
                case Segment.Key key -> parent instanceof NbtTag.CompoundTag compound ? compound.get(key.name()) : null;
                case Segment.Index index -> element(parent, index.index());
            };

            if (current == null)
                return Optional.empty();
        }

        return Optional.of(current);
    }

    @Override
    public String toString() {
        var builder = new StringBuilder();
        for (Segment segment : segments) {
            switch (segment) {
                case Segment.Key key -> {
                    if (!builder.isEmpty()) {
                        builder.append('.');
                    }

                    builder.append(SnbtWriter.isPlainKey(key.name()) ? key.name() : SnbtWriter.quote(key.name()));
                }

                case Segment.Index index -> builder.append('[').append(index.index()).append(']');
            }
        }

        return builder.toString();
    }

    private NbtPath append(Segment segment) {
        List<Segment> extended = new ArrayList<>(segments);
        extended.add(segment);
        return new NbtPath(extended);
    }

    private static NbtTag element(NbtTag container, int index) {
        if (index < 0 || index >= container.size())
            return null;

        return switch (container) {
            case NbtTag.ListTag list -> list.elements().get(index);
            case NbtTag.ByteArrayTag array -> new NbtTag.ByteTag(array.values()[index]);
            case NbtTag.IntArrayTag array -> new NbtTag.IntTag(array.values()[index]);
            case NbtTag.LongArrayTag array -> new NbtTag.LongTag(array.values()[index]);
            default -> null;
        };
    }

    /**
     * One step of a path.
     */
    public sealed interface Segment permits Segment.Key, Segment.Index {
        /**
         * Step into a compound entry.
         *
         * @param name the entry name
         */
        record Key(String name) implements Segment {
            /**
             * Validates the entry name.
             *
             * @param name the entry name
             */
            public Key {
                Objects.requireNonNull(name, "name");
            }
        }

        /**
         * Step into a list or array element.
         *
         * @param index the element index
         */
        record Index(int index) implements Segment {
        }
    }
}
