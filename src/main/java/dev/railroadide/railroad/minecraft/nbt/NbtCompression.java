package dev.railroadide.railroad.minecraft.nbt;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Compression formats used to store NBT on disk.
 */
public enum NbtCompression {
    /**
     * Stored without compression, as in Bedrock files and some region chunks.
     */
    NONE("None"),
    /**
     * GZip, used by level.dat, player data, structures and schematics.
     */
    GZIP("GZip"),
    /**
     * Zlib (deflate with a two-byte header), used by most region chunks.
     */
    ZLIB("Zlib");

    private final String displayName;

    NbtCompression(String displayName) {
        this.displayName = displayName;
    }

    /**
     * Guesses the compression of stored data from its leading bytes.
     *
     * @param data the stored bytes
     * @return the detected compression, {@link #NONE} when no known header is present
     */
    public static NbtCompression detect(byte[] data) {
        if (data.length >= 2 && (data[0] & 0xFF) == 0x1F && (data[1] & 0xFF) == 0x8B)
            return GZIP;

        if (data.length >= 2 && (data[0] & 0x0F) == 8 && (((data[0] & 0xFF) << 8) | (data[1] & 0xFF)) % 31 == 0)
            return ZLIB;

        return NONE;
    }

    /**
     * Returns the name shown for this compression.
     *
     * @return the human-readable name
     */
    public String displayName() {
        return displayName;
    }

    /**
     * Decompresses stored bytes.
     *
     * @param data the stored bytes
     * @return the uncompressed bytes
     * @throws NbtFormatException if the data is not valid for this compression
     */
    public byte[] decompress(byte[] data) throws NbtFormatException {
        if (this == NONE)
            return data;

        try (InputStream input = wrap(new ByteArrayInputStream(data))) {
            return input.readAllBytes();
        } catch (IOException exception) {
            throw new NbtFormatException("Could not decompress " + displayName + " data", exception);
        }
    }

    /**
     * Compresses bytes for storage.
     *
     * @param data the uncompressed bytes
     * @return the stored bytes
     */
    public byte[] compress(byte[] data) {
        if (this == NONE)
            return data;

        var buffer = new ByteArrayOutputStream();
        try (OutputStream output = this == GZIP ? new GZIPOutputStream(buffer) : new DeflaterOutputStream(buffer)) {
            output.write(data);
        } catch (IOException exception) {
            throw new IllegalStateException("In-memory compression failed", exception);
        }

        return buffer.toByteArray();
    }

    private InputStream wrap(InputStream input) throws IOException {
        return switch (this) {
            case NONE -> input;
            case GZIP -> new GZIPInputStream(input);
            case ZLIB -> new InflaterInputStream(input);
        };
    }
}
