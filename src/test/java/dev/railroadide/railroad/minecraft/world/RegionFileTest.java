package dev.railroadide.railroad.minecraft.world;

import dev.railroadide.railroad.minecraft.nbt.NbtSerializer;
import dev.railroadide.railroad.minecraft.nbt.io.NbtCompression;
import dev.railroadide.railroad.minecraft.nbt.tag.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.CompoundTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.StringTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RegionFileTest {
    @Test
    public void chunksAreListedAndDecodedWithTheirCompression(@TempDir Path directory) throws IOException {
        NbtTag first = chunk(1);
        NbtTag second = chunk(2);
        ByteBuffer region = ByteBuffer.allocate(RegionFile.SECTOR_SIZE * 4);
        writeChunk(region, 0, 2, NbtCompression.ZLIB.compress(bytes(first)), 2, 1_700_000_000);
        writeChunk(region, 33, 3, NbtCompression.GZIP.compress(bytes(second)), 1, 0);

        Path file = directory.resolve("r.-1.2.mca");
        Files.write(file, region.array());
        RegionFile regionFile = RegionFile.read(file);

        assertEquals(-1, regionFile.regionX().orElseThrow());
        assertEquals(2, regionFile.regionZ().orElseThrow());
        List<RegionFile.RegionChunk> chunks = regionFile.chunks();
        assertEquals(List.of(new RegionFile.RegionChunk(0, 0, 2, 1, 1_700_000_000),
            new RegionFile.RegionChunk(1, 1, 3, 1, 0)), chunks);
        assertEquals(first, regionFile.readChunk(chunks.get(0)));
        assertEquals(second, regionFile.readChunk(chunks.get(1)));
    }

    @Test
    public void externalChunksAreReadFromTheirMccFile(@TempDir Path directory) throws IOException {
        NbtTag large = chunk(3);
        ByteBuffer region = ByteBuffer.allocate(RegionFile.SECTOR_SIZE * 3);
        writeChunk(region, 1, 2, new byte[0], 0x80 | 2, 0);
        Path file = directory.resolve("r.1.0.mca");
        Files.write(file, region.array());
        Files.write(directory.resolve("c.33.0.mcc"), NbtCompression.ZLIB.compress(bytes(large)));

        RegionFile regionFile = RegionFile.read(file);
        assertEquals(large, regionFile.readChunk(regionFile.chunks().getFirst()));
    }

    @Test
    public void unsupportedAndDamagedChunksFailCleanly() throws IOException {
        ByteBuffer region = ByteBuffer.allocate(RegionFile.SECTOR_SIZE * 3);
        writeChunk(region, 0, 2, new byte[]{1, 2, 3}, 4, 0);
        writeChunk(region, 1, 9, new byte[0], 2, 0);
        RegionFile regionFile = RegionFile.of(region.array(), null);

        assertTrue(regionFile.regionX().isEmpty());
        assertThrows(WorldFormatException.class, () -> regionFile.readChunk(regionFile.chunks().get(0)));
        assertThrows(WorldFormatException.class, () -> regionFile.readChunk(regionFile.chunks().get(1)));
        assertTrue(RegionFile.of(new byte[0], null).chunks().isEmpty());
        assertThrows(WorldFormatException.class, () -> RegionFile.of(new byte[100], null));
    }

    private static NbtTag chunk(int x) {
        return new CompoundTag(Map.of("xPos", new IntTag(x), "Status", new StringTag("minecraft:full")));
    }

    private static byte[] bytes(NbtTag tag) {
        return NbtSerializer.serialize(new CompoundTag(Map.of("", tag)));
    }

    private static void writeChunk(
        ByteBuffer region,
        int slot,
        int sector,
        byte[] payload,
        int compressionType,
        int timestamp
    ) {
        region.putInt(slot * 4, (sector << 8) | 1);
        region.putInt(RegionFile.SECTOR_SIZE + slot * 4, timestamp);
        int start = sector * RegionFile.SECTOR_SIZE;
        if (start >= region.capacity())
            return;

        region.putInt(start, payload.length + 1);
        region.put(start + 4, (byte) compressionType);
        region.put(start + 5, payload);
    }
}
