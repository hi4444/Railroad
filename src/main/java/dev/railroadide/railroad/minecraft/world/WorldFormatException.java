package dev.railroadide.railroad.minecraft.world;

import java.io.IOException;

/**
 * Thrown when a region file, chunk or structure holds data that cannot be read.
 */
public class WorldFormatException extends IOException {
    /**
     * Creates an exception with a message.
     *
     * @param message what is wrong with the data
     */
    public WorldFormatException(String message) {
        super(message);
    }

    /**
     * Creates an exception with a message and the failure that caused it.
     *
     * @param message what is wrong with the data
     * @param cause the underlying failure
     */
    public WorldFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
