package dev.railroadide.railroad.minecraft.nbt;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * A decoded Java Edition NBT file together with the compression it was stored in.
 *
 * @param root the root name and value
 * @param compression the compression the file used
 */
public record NbtFile(NamedTag root, NbtCompression compression) {
    /**
     * Validates the components.
     *
     * @param root the root name and value
     * @param compression the compression the file used
     */
    public NbtFile {
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(compression, "compression");
    }

    /**
     * Reads a file, detecting its compression.
     *
     * @param path the file to read
     * @return the decoded file
     * @throws IOException if the file cannot be read or is not NBT
     */
    public static NbtFile read(Path path) throws IOException {
        return read(Files.readAllBytes(path));
    }

    /**
     * Decodes stored bytes, detecting their compression.
     *
     * @param stored the bytes as stored on disk
     * @return the decoded file
     * @throws NbtFormatException if the bytes are not NBT
     */
    public static NbtFile read(byte[] stored) throws NbtFormatException {
        NbtCompression compression = NbtCompression.detect(stored);
        return new NbtFile(NbtReader.readExactly(compression.decompress(stored)), compression);
    }
}
