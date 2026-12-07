package dev.railroadide.railroad.minecraft.world;

import dev.railroadide.railroad.minecraft.nbt.NbtParser;
import dev.railroadide.railroad.minecraft.nbt.io.NbtCompression;
import dev.railroadide.railroad.minecraft.nbt.io.exception.NbtParseException;
import dev.railroadide.railroad.minecraft.nbt.tag.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.CompoundTag;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Anvil ({@code .mca}) and McRegion ({@code .mcr}) files, which store up to 32 by 32 chunks, each as its own
 * compressed NBT document.
 */
public final class RegionFile {
    /**
     * Number of chunk slots along each side of a region.
     */
    public static final int REGION_SIZE = 32;
    /**
     * Size of one storage sector in bytes.
     */
    public static final int SECTOR_SIZE = 4096;

    private static final Pattern REGION_NAME = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mc[ar]");
    private static final int EXTERNAL_FLAG = 0x80;
    private final byte[] data;
    private final @Nullable Path directory;
    private final @Nullable Integer regionX;
    private final @Nullable Integer regionZ;
    private final List<RegionChunk> chunks;

    private RegionFile(byte[] data, @Nullable Path location) throws WorldFormatException {
        if (data.length < SECTOR_SIZE * 2 && data.length != 0)
            throw new WorldFormatException("A region file needs an 8192-byte header");

        this.data = data;
        this.directory = location == null ? null : location.toAbsolutePath().getParent();
        Matcher matcher = location == null ? null : REGION_NAME.matcher(location.getFileName().toString());
        boolean named = matcher != null && matcher.matches();
        this.regionX = named ? Integer.valueOf(matcher.group(1)) : null;
        this.regionZ = named ? Integer.valueOf(matcher.group(2)) : null;
        this.chunks = readChunkTable();
    }

    /**
     * Reads a region file. Its name, such as {@code r.-1.2.mca}, supplies the region coordinates.
     *
     * @param path the region file
     * @return the parsed region
     * @throws IOException if the file cannot be read or has no valid header
     */
    public static RegionFile read(Path path) throws IOException {
        return new RegionFile(Files.readAllBytes(path), path);
    }

    /**
     * Parses region bytes held in memory.
     *
     * @param data the region file contents
     * @param location the file the data came from, used for coordinates and external chunks; may be null
     * @return the parsed region
     * @throws WorldFormatException if the data has no valid header
     */
    public static RegionFile of(byte[] data, @Nullable Path location) throws WorldFormatException {
        return new RegionFile(data, location);
    }

    /**
     * Returns the chunks present in this region, ordered by slot.
     *
     * @return the stored chunks
     */
    public List<RegionChunk> chunks() {
        return chunks;
    }

    /**
     * Returns the region X coordinate parsed from the file name.
     *
     * @return the coordinate, or empty when the name does not follow {@code r.X.Z.mca}
     */
    public OptionalInt regionX() {
        return regionX == null ? OptionalInt.empty() : OptionalInt.of(regionX);
    }

    /**
     * Returns the region Z coordinate parsed from the file name.
     *
     * @return the coordinate, or empty when the name does not follow {@code r.X.Z.mca}
     */
    public OptionalInt regionZ() {
        return regionZ == null ? OptionalInt.empty() : OptionalInt.of(regionZ);
    }

    /**
     * Decodes one chunk.
     *
     * @param chunk a chunk from {@link #chunks()}
     * @return the chunk's root tag
     * @throws IOException if the chunk data is damaged, stored externally and missing, or uses an unsupported
     *             compression
     */
    public NbtTag readChunk(RegionChunk chunk) throws IOException {
        int start = chunk.sectorOffset() * SECTOR_SIZE;
        if (start + 5 > data.length)
            throw new WorldFormatException("Chunk data lies outside the file");

        ByteBuffer header = ByteBuffer.wrap(data, start, 5);
        int length = header.getInt();
        int compressionType = header.get() & 0xFF;
        if (length < 1 || start + 4 + length > data.length)
            throw new WorldFormatException("Chunk length " + length + " is invalid");

        byte[] stored;
        if ((compressionType & EXTERNAL_FLAG) != 0) {
            stored = Files.readAllBytes(externalChunkPath(chunk));
        } else {
            stored = new byte[length - 1];
            System.arraycopy(data, start + 5, stored, 0, stored.length);
        }

        NbtCompression compression = switch (compressionType & ~EXTERNAL_FLAG) {
            case 1 -> NbtCompression.GZIP;
            case 2 -> NbtCompression.ZLIB;
            case 3 -> NbtCompression.NONE;
            case 4 -> throw new WorldFormatException("LZ4-compressed chunks are not supported");

            case 127 -> throw new WorldFormatException("Chunks using a custom compression are not supported");

            default -> throw new WorldFormatException("Unknown chunk compression " + compressionType);
        };

        try {
            NbtTag named = NbtParser.parse(compression.decompress(stored));
            if (named instanceof CompoundTag wrapper && wrapper.entries().size() == 1)
                return wrapper.entries().values().iterator().next();

            throw new WorldFormatException("Chunk data has no root compound");
        } catch (NbtParseException exception) {
            throw new WorldFormatException("Chunk data is not valid NBT", exception);
        }
    }

    private Path externalChunkPath(RegionChunk chunk) throws WorldFormatException {
        if (directory == null || regionX == null || regionZ == null)
            throw new WorldFormatException("The external chunk file cannot be located");

        int chunkX = regionX * REGION_SIZE + chunk.localX();
        int chunkZ = regionZ * REGION_SIZE + chunk.localZ();
        return directory.resolve("c." + chunkX + "." + chunkZ + ".mcc");
    }

    private List<RegionChunk> readChunkTable() {
        List<RegionChunk> present = new ArrayList<>();
        if (data.length == 0)
            return List.copyOf(present);

        ByteBuffer table = ByteBuffer.wrap(data);
        for (int index = 0; index < REGION_SIZE * REGION_SIZE; index++) {
            int location = table.getInt(index * 4);
            int timestamp = table.getInt(SECTOR_SIZE + index * 4);
            int sectorOffset = location >>> 8;
            int sectorCount = location & 0xFF;
            if (sectorOffset >= 2 && sectorCount > 0) {
                present.add(new RegionChunk(index % REGION_SIZE, index / REGION_SIZE, sectorOffset, sectorCount,
                    timestamp));
            }
        }

        return List.copyOf(present);
    }

    /**
     * Location of one chunk inside a region file.
     *
     * @param localX the chunk's X position inside the region, 0 to 31
     * @param localZ the chunk's Z position inside the region, 0 to 31
     * @param sectorOffset the first sector holding the chunk
     * @param sectorCount the number of sectors reserved for the chunk
     * @param timestamp the last save time in seconds since the epoch
     */
    public record RegionChunk(int localX, int localZ, int sectorOffset, int sectorCount, int timestamp) {
    }
}
