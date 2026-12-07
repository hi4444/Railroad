package dev.railroadide.railroad.ide.ui.region;

import dev.railroadide.railroad.minecraft.nbt.snbt.SnbtFormat;
import dev.railroadide.railroad.minecraft.nbt.tag.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ByteArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ByteTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.CompoundTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ListTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.LongArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.LongTag;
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
public record NbtDataPath(List<Segment> segments) {
    /**
     * The path of the root tag itself.
     */
    public static final NbtDataPath ROOT = new NbtDataPath(List.of());

    /**
     * Copies the segments.
     *
     * @param segments the steps from the root
     */
    public NbtDataPath {
        segments = List.copyOf(segments);
    }

    /**
     * Extends this path into a compound entry.
     *
     * @param key the entry name
     * @return the longer path
     */
    public NbtDataPath child(String key) {
        return append(new Segment.Key(key));
    }

    /**
     * Extends this path into a list or array element.
     *
     * @param index the element index
     * @return the longer path
     */
    public NbtDataPath child(int index) {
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
                case Segment.Key key ->
                    parent instanceof CompoundTag compound ? compound.entries().get(key.name()) : null;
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

                    NbtTag.writeSnbtKey(builder, key.name(), new SnbtFormat(false));
                }

                case Segment.Index index -> builder.append('[').append(index.index()).append(']');
            }
        }

        return builder.toString();
    }

    private NbtDataPath append(Segment segment) {
        List<Segment> extended = new ArrayList<>(segments);
        extended.add(segment);
        return new NbtDataPath(extended);
    }

    private static NbtTag element(NbtTag container, int index) {
        if (index < 0 || index >= NbtTags.size(container))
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
