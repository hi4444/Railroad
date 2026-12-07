package dev.railroadide.railroad.ide.ui.nbt;

import dev.railroadide.railroad.minecraft.nbt.NamedTag;

import java.io.IOException;

/**
 * One independently decoded document shown by the viewer: the whole file, or one chunk of a region file. Chunks are
 * decoded on first use and cached.
 */
public final class NbtRoot {
    private final String label;
    private final Loader loader;
    private NamedTag loaded;
    private IOException failure;

    /**
     * Creates a root decoded on demand.
     *
     * @param label the name shown for the root
     * @param loader decodes the root
     */
    public NbtRoot(String label, Loader loader) {
        this.label = label;
        this.loader = loader;
    }

    /**
     * Returns the name shown for this root.
     *
     * @return the label
     */
    public String label() {
        return label;
    }

    /**
     * Decodes the root on first call and returns the cached result afterwards.
     *
     * @return the root tag
     * @throws IOException if decoding failed, now or on an earlier call
     */
    public synchronized NamedTag load() throws IOException {
        if (loaded != null)
            return loaded;

        if (failure != null)
            throw failure;

        try {
            loaded = loader.load();
            return loaded;
        } catch (IOException exception) {
            failure = exception;
            throw exception;
        }
    }

    /**
     * Decodes the root when it is first needed.
     */
    @FunctionalInterface
    public interface Loader {
        /**
         * Decodes the root.
         *
         * @return the root tag
         * @throws IOException if the data cannot be decoded
         */
        NamedTag load() throws IOException;
    }
}
