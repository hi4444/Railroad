package dev.railroadide.railroad.minecraft.world;

import dev.railroadide.railroad.minecraft.nbt.tag.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ByteTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.CompoundTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ListTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.LongArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.StringTag;
import dev.railroadide.railroad.minecraft.nbt.tag.type.NbtTagType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class BlockVolumeTest {
    @Test
    public void modernChunkSectionsAreUnpackedAtTheirWorldHeight() throws WorldFormatException {
        long[] data = new long[256];
        data[0] = 1L | (1L << 4);
        NbtTag chunk = compound(Map.of(
            "DataVersion", new IntTag(3700),
            "sections", list(List.of(compound(Map.of(
                "Y", new ByteTag((byte) -4),
                "block_states", compound(Map.of(
                    "palette", palette("minecraft:air", "minecraft:stone"),
                    "data", new LongArrayTag(data)))))))));

        BlockVolume volume = BlockVolume.readChunk(chunk);

        assertEquals(16, volume.sizeY());
        assertEquals(-64, volume.minY());
        assertEquals("minecraft:stone", volume.blockAt(0, 0, 0));
        assertEquals("minecraft:stone", volume.blockAt(1, 0, 0));
        assertEquals(BlockVolume.AIR, volume.blockAt(2, 0, 0));
        assertEquals(BlockVolume.AIR, volume.blockAt(0, 99, 0));
        assertEquals(2, volume.filledCount());
        assertEquals(0, volume.highestFilledLayer());
    }

    @Test
    public void legacyChunkEntriesMaySpanTwoLongs() throws WorldFormatException {
        String[] names = new String[33];
        names[0] = "minecraft:air";
        for (int index = 1; index < names.length; index++) {
            names[index] = "minecraft:test_" + index;
        }

        long[] data = new long[16 * 16 * 16 * 6 / 64];
        data[0] = 32L << 60;
        data[1] = 32L >>> 4;
        NbtTag chunk = compound(Map.of(
            "DataVersion", new IntTag(2230),
            "Level", compound(Map.of("Sections", list(List.of(compound(Map.of(
                "Y", new ByteTag((byte) 0),
                "Palette", palette(names),
                "BlockStates", new LongArrayTag(data)))))))));

        BlockVolume volume = BlockVolume.readChunk(chunk);

        assertEquals("minecraft:test_32", volume.blockAt(10, 0, 0));
        assertEquals(BlockVolume.AIR, volume.blockAt(9, 0, 0));
        assertEquals(1, volume.filledCount());
    }

    @Test
    public void joinedChunksSitSideBySideAtTheirWorldHeight() throws WorldFormatException {
        BlockVolume low = chunkWithStoneAtOrigin(-4);
        BlockVolume high = chunkWithStoneAtOrigin(0);

        BlockVolume joined = BlockVolume.join(2, Arrays.asList(low, null, null, high));

        assertEquals(32, joined.sizeX());
        assertEquals(32, joined.sizeZ());
        assertEquals(-64, joined.minY());
        assertEquals(80, joined.sizeY());
        assertEquals("minecraft:stone", joined.blockAt(0, 0, 0));
        assertEquals("minecraft:stone", joined.blockAt(16, 64, 16));
        assertEquals(BlockVolume.AIR, joined.blockAt(16, 0, 16));
        assertEquals(2, joined.filledCount());
    }

    @Test
    public void joiningOnlyMissingChunksIsRejected() {
        assertThrows(WorldFormatException.class, () -> BlockVolume.join(1, Collections.singletonList(null)));
    }

    @Test
    public void chunksFromBeforeBlockPalettesAreRejected() {
        NbtTag chunk = compound(Map.of("DataVersion", new IntTag(1343)));

        assertThrows(WorldFormatException.class, () -> BlockVolume.readChunk(chunk));
    }

    @Test
    public void structureBlocksArePlacedAtTheirPositions() throws WorldFormatException {
        BlockVolume volume = BlockVolume.readStructure(structure(new int[]{2, 2, 1},
            block(0, 0, 0, 0), block(1, 1, 0, 1)));

        assertEquals(2, volume.sizeX());
        assertEquals("minecraft:stone", volume.blockAt(0, 0, 0));
        assertEquals("minecraft:glass", volume.blockAt(1, 1, 0));
        assertEquals(BlockVolume.AIR, volume.blockAt(1, 0, 0));
        assertEquals(1, volume.highestFilledLayer());
    }

    @Test
    public void structureBlocksOutsideTheSizeAreRejected() {
        NbtTag structure = structure(new int[]{1, 1, 1}, block(1, 0, 0, 0));

        assertThrows(WorldFormatException.class, () -> BlockVolume.readStructure(structure));
    }

    private static BlockVolume chunkWithStoneAtOrigin(int sectionY) throws WorldFormatException {
        long[] data = new long[256];
        data[0] = 1L;
        return BlockVolume.readChunk(compound(Map.of(
            "DataVersion", new IntTag(3700),
            "sections", list(List.of(compound(Map.of(
                "Y", new ByteTag((byte) sectionY),
                "block_states", compound(Map.of(
                    "palette", palette("minecraft:air", "minecraft:stone"),
                    "data", new LongArrayTag(data))))))))));
    }

    public static NbtTag structure(int[] size, NbtTag... blocks) {
        return compound(Map.of(
            "size", list(List.of(new IntTag(size[0]), new IntTag(size[1]),
                new IntTag(size[2]))),
            "palette", palette("minecraft:stone", "minecraft:glass"),
            "blocks", list(List.of(blocks))));
    }

    public static NbtTag block(int x, int y, int z, int state) {
        return compound(Map.of(
            "pos", list(List.of(new IntTag(x), new IntTag(y), new IntTag(z))),
            "state", new IntTag(state)));
    }

    private static NbtTag palette(String... names) {
        List<NbtTag> entries = new ArrayList<>();
        for (String name : names) {
            entries.add(compound(Map.of("Name", new StringTag(name))));
        }

        return list(entries);
    }

    private static CompoundTag compound(Map<String, NbtTag> entries) {
        return new CompoundTag(new LinkedHashMap<>(entries));
    }

    private static ListTag list(List<NbtTag> elements) {
        byte tagId = switch (elements.isEmpty() ? null : elements.getFirst()) {
            case IntTag _ -> NbtTagType.INT.getId();
            case CompoundTag _ -> NbtTagType.COMPOUND.getId();
            case null, default -> NbtTagType.END.getId();
        };

        return new ListTag(tagId, List.copyOf(elements));
    }
}
