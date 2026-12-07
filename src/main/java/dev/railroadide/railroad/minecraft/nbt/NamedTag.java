package dev.railroadide.railroad.minecraft.nbt;

import java.util.Objects;

/**
 * A root tag together with the name stored before it.
 *
 * @param name the root name, often empty
 * @param tag the root value
 */
public record NamedTag(String name, NbtTag tag) {
    /**
     * Validates the name and value.
     *
     * @param name the root name
     * @param tag the root value
     */
    public NamedTag {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(tag, "tag");
    }
}
