package dev.railroadide.railroad.minecraft.nbt;

import java.io.IOException;
import java.io.Serial;

/**
 * Signals data that is not valid NBT or uses an unsupported encoding.
 */
public class NbtFormatException extends IOException {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a description of the problem.
     *
     * @param message the problem description
     */
    public NbtFormatException(String message) {
        super(message);
    }

    /**
     * Creates an exception caused by a lower-level failure.
     *
     * @param message the problem description
     * @param cause the underlying failure
     */
    public NbtFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
