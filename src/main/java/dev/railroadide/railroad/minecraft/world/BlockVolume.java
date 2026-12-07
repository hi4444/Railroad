package dev.railroadide.railroad.minecraft.world;

import dev.railroadide.railroad.minecraft.nbt.tag.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ByteTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.CompoundTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ListTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.LongArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.LongTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ShortTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.StringTag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A box of Minecraft blocks decoded from a chunk or a structure file. Positions are relative to the box, with
 * {@code y} counted from {@link #minY()}.
 */
public final class BlockVolume {
    /**
     * The block name used for empty space.
     */
    public static final String AIR = "minecraft:air";
    /**
     * The width and depth of a chunk.
     */
    public static final int CHUNK_WIDTH = 16;
    /**
     * The data version of 20w17a, the first snapshot that stopped packed block states spanning two longs.
     */
    public static final int NON_SPANNING_DATA_VERSION = 2527;
    /**
     * The data version of 17w47a, the first snapshot that stored blocks by name in a palette.
     */
    public static final int PALETTE_DATA_VERSION = 1451;

    private static final int SECTION_HEIGHT = 16;
    private static final int SECTION_VOLUME = SECTION_HEIGHT * CHUNK_WIDTH * CHUNK_WIDTH;

    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final int minY;
    private final List<String> palette;
    private final int[] blocks;

    private BlockVolume(int sizeX, int sizeY, int sizeZ, int minY, List<String> palette, int[] blocks) {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.minY = minY;
        this.palette = List.copyOf(palette);
        this.blocks = blocks;
    }

    /**
     * Decodes the blocks of a chunk from a region file. Chunks saved by Minecraft 1.13 and newer are supported.
     *
     * @param chunk the chunk's root compound
     * @return the chunk's blocks, sixteen wide and deep and as tall as its saved sections
     * @throws WorldFormatException if the chunk has no readable block data or predates block palettes
     */
    public static BlockVolume readChunk(NbtTag chunk) throws WorldFormatException {
        CompoundTag root = compound(chunk, "chunk");
        int dataVersion = intValue(root.entries().get("DataVersion"), 0);
        if (dataVersion != 0 && dataVersion < PALETTE_DATA_VERSION)
            throw new WorldFormatException(
                "Chunks saved before Minecraft 1.13 store blocks by number and can't be shown");

        boolean modern = root.entries().get("sections") instanceof ListTag;
        CompoundTag level = modern ? root : root.entries().get("Level") instanceof CompoundTag tag ? tag : null;
        if (level == null || !(level.entries().get(modern ? "sections" : "Sections") instanceof ListTag sections))
            throw new WorldFormatException("This chunk has no block sections");

        boolean spanning = dataVersion != 0 && dataVersion < NON_SPANNING_DATA_VERSION;
        Map<Integer, Section> byY = new HashMap<>();
        for (NbtTag element : sections.entries()) {
            if (!(element instanceof CompoundTag section))
                continue;

            Section decoded = modern ? modernSection(section) : legacySection(section, spanning);
            if (decoded != null) {
                byY.put(intValue(section.entries().get("Y"), 0), decoded);
            }
        }

        if (byY.isEmpty())
            throw new WorldFormatException("This chunk has no blocks yet");

        int lowestSection = byY.keySet().stream().min(Integer::compare).orElseThrow();
        int highestSection = byY.keySet().stream().max(Integer::compare).orElseThrow();
        int height = (highestSection - lowestSection + 1) * SECTION_HEIGHT;
        var palette = new PaletteBuilder();
        int[] blocks = new int[CHUNK_WIDTH * height * CHUNK_WIDTH];
        byY.forEach((sectionY, section) -> {
            int baseY = (sectionY - lowestSection) * SECTION_HEIGHT;
            for (int index = 0; index < SECTION_VOLUME; index++) {
                int y = index / (CHUNK_WIDTH * CHUNK_WIDTH);
                int z = (index / CHUNK_WIDTH) % CHUNK_WIDTH;
                int x = index % CHUNK_WIDTH;
                blocks[indexOf(x, baseY + y, z, CHUNK_WIDTH, CHUNK_WIDTH)] = palette.id(section.blockAt(index));
            }
        });

        return new BlockVolume(CHUNK_WIDTH, height, CHUNK_WIDTH, lowestSection * SECTION_HEIGHT, palette.names(),
            blocks);
    }

    /**
     * Places chunks side by side in one volume so neighbouring chunks can be drawn together. Chunks of different
     * heights are lined up by their world height.
     *
     * @param columns the number of chunks along x
     * @param chunks the chunks row by row along z, each {@link #CHUNK_WIDTH} wide and deep; a null entry is left empty
     * @return the joined volume
     * @throws WorldFormatException if every entry is null
     */
    public static BlockVolume join(int columns, List<@Nullable BlockVolume> chunks) throws WorldFormatException {
        int rows = Math.ceilDiv(chunks.size(), columns);
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (BlockVolume chunk : chunks) {
            if (chunk == null)
                continue;

            lowest = Math.min(lowest, chunk.minY);
            highest = Math.max(highest, chunk.minY + chunk.sizeY);
        }

        if (lowest == Integer.MAX_VALUE)
            throw new WorldFormatException("None of these chunks have blocks yet");

        int sizeX = columns * CHUNK_WIDTH;
        int sizeZ = rows * CHUNK_WIDTH;
        int height = highest - lowest;
        var palette = new PaletteBuilder();
        int[] blocks = new int[sizeX * height * sizeZ];
        for (int index = 0; index < chunks.size(); index++) {
            BlockVolume chunk = chunks.get(index);
            if (chunk == null)
                continue;

            int[] ids = new int[chunk.palette.size()];
            for (int entry = 0; entry < ids.length; entry++) {
                ids[entry] = palette.id(chunk.palette.get(entry));
            }

            int baseX = (index % columns) * CHUNK_WIDTH;
            int baseZ = (index / columns) * CHUNK_WIDTH;
            int baseY = chunk.minY - lowest;
            for (int y = 0; y < chunk.sizeY; y++) {
                for (int z = 0; z < CHUNK_WIDTH; z++) {
                    for (int x = 0; x < CHUNK_WIDTH; x++) {
                        blocks[indexOf(baseX + x, baseY + y, baseZ + z, sizeX,
                            sizeZ)] = ids[chunk.blocks[indexOf(x, y, z, chunk.sizeX, chunk.sizeZ)]];
                    }
                }
            }
        }

        return new BlockVolume(sizeX, height, sizeZ, lowest, palette.names(), blocks);
    }

    /**
     * Decodes a structure file such as those saved by structure blocks.
     *
     * @param structure the structure's root compound
     * @return the structure's blocks, with empty space where it stores none
     * @throws WorldFormatException if the size, palette or block list is missing or out of range
     */
    public static BlockVolume readStructure(NbtTag structure) throws WorldFormatException {
        CompoundTag root = compound(structure, "structure");
        int[] size = intList(root.entries().get("size"));
        if (size.length != 3 || size[0] <= 0 || size[1] <= 0 || size[2] <= 0)
            throw new WorldFormatException("This structure has no size");

        NbtTag paletteTag = root.entries().get("palette");
        if (paletteTag == null && root.entries().get("palettes") instanceof ListTag palettes
            && !palettes.entries().isEmpty()) {
            paletteTag = palettes.entries().getFirst();
        }

        List<String> stateNames = paletteNames(paletteTag);
        var palette = new PaletteBuilder();
        int[] blocks = new int[size[0] * size[1] * size[2]];
        if (root.entries().get("blocks") instanceof ListTag blockList) {
            for (NbtTag element : blockList.entries()) {
                if (!(element instanceof CompoundTag block))
                    continue;

                int[] position = intList(block.entries().get("pos"));
                int state = intValue(block.entries().get("state"), -1);
                if (position.length != 3 || state < 0 || state >= stateNames.size())
                    throw new WorldFormatException("A structure block has a bad position or state");

                if (position[0] < 0 || position[1] < 0 || position[2] < 0 || position[0] >= size[0]
                    || position[1] >= size[1] || position[2] >= size[2])
                    throw new WorldFormatException("A structure block lies outside the structure");

                blocks[indexOf(position[0], position[1], position[2], size[0], size[2])] = palette
                    .id(stateNames.get(state));
            }
        }

        return new BlockVolume(size[0], size[1], size[2], 0, palette.names(), blocks);
    }

    /**
     * Returns the width of the volume along x.
     *
     * @return the number of blocks along x
     */
    public int sizeX() {
        return sizeX;
    }

    /**
     * Returns the height of the volume.
     *
     * @return the number of blocks along y
     */
    public int sizeY() {
        return sizeY;
    }

    /**
     * Returns the depth of the volume along z.
     *
     * @return the number of blocks along z
     */
    public int sizeZ() {
        return sizeZ;
    }

    /**
     * Returns the world height of the bottom layer, such as -64 for a chunk from Minecraft 1.18 or newer.
     *
     * @return the world y of relative y zero
     */
    public int minY() {
        return minY;
    }

    /**
     * Returns the block at a position inside the volume.
     *
     * @param x the position along x, from zero
     * @param y the position along y, from zero at {@link #minY()}
     * @param z the position along z, from zero
     * @return the block name without its properties, or {@link #AIR} outside the volume
     */
    public String blockAt(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= sizeX || y >= sizeY || z >= sizeZ)
            return AIR;

        return palette.get(blocks[indexOf(x, y, z, sizeX, sizeZ)]);
    }

    /**
     * Counts the blocks that are not air.
     *
     * @return the number of filled positions
     */
    public int filledCount() {
        boolean[] invisible = invisiblePaletteEntries();
        int count = 0;
        for (int block : blocks) {
            if (!invisible[block]) {
                count++;
            }
        }

        return count;
    }

    /**
     * Finds the highest layer holding a visible block, so a view can skip the empty sky above it.
     *
     * @return the relative y of that layer, or -1 when every block is air
     */
    public int highestFilledLayer() {
        boolean[] invisible = invisiblePaletteEntries();
        int layerSize = sizeX * sizeZ;
        for (int index = blocks.length - 1; index >= 0; index--) {
            if (!invisible[blocks[index]])
                return index / layerSize;
        }

        return -1;
    }

    private boolean[] invisiblePaletteEntries() {
        boolean[] invisible = new boolean[palette.size()];
        for (int index = 0; index < invisible.length; index++) {
            invisible[index] = BlockColors.isInvisible(palette.get(index));
        }

        return invisible;
    }

    private static int indexOf(int x, int y, int z, int sizeX, int sizeZ) {
        return (y * sizeZ + z) * sizeX + x;
    }

    private static Section modernSection(CompoundTag section) throws WorldFormatException {
        if (!(section.entries().get("block_states") instanceof CompoundTag states))
            return null;

        List<String> names = paletteNames(states.entries().get("palette"));
        if (names.isEmpty())
            return null;

        long[] data = states.entries().get("data") instanceof LongArrayTag longs ? longs.value() : new long[0];
        return new Section(names, data, false);
    }

    private static Section legacySection(CompoundTag section, boolean spanning) throws WorldFormatException {
        if (!(section.entries().get("Palette") instanceof ListTag))
            return null;

        List<String> names = paletteNames(section.entries().get("Palette"));
        if (names.isEmpty())
            return null;

        long[] data = section.entries().get("BlockStates") instanceof LongArrayTag longs ? longs.value() : new long[0];
        return new Section(names, data, spanning);
    }

    private static List<String> paletteNames(NbtTag paletteTag) throws WorldFormatException {
        if (!(paletteTag instanceof ListTag list))
            throw new WorldFormatException("A block palette is missing");

        List<String> names = new ArrayList<>(list.entries().size());
        for (NbtTag element : list.entries()) {
            if (!(element instanceof CompoundTag entry) || !(entry.entries().get("Name") instanceof StringTag name))
                throw new WorldFormatException("A block palette entry has no name");

            names.add(name.value());
        }

        return names;
    }

    private static CompoundTag compound(NbtTag tag, String what) throws WorldFormatException {
        if (tag instanceof CompoundTag compound)
            return compound;

        throw new WorldFormatException("The " + what + " root is not a compound");
    }

    private static int intValue(NbtTag tag, int fallback) {
        return switch (tag) {
            case ByteTag value -> value.value();
            case ShortTag value -> value.value();
            case IntTag value -> value.value();
            case LongTag value -> (int) value.value();
            case null, default -> fallback;
        };
    }

    private static int[] intList(NbtTag tag) {
        if (tag instanceof IntArrayTag array)
            return array.value();

        if (!(tag instanceof ListTag list))
            return new int[0];

        int[] values = new int[list.entries().size()];
        for (int index = 0; index < values.length; index++) {
            values[index] = intValue(list.entries().get(index), Integer.MIN_VALUE);
        }

        return values;
    }

    private record Section(List<String> palette, long[] data, boolean spanning) {
        private Section {
            palette = List.copyOf(palette);
        }

        private String blockAt(int index) {
            if (palette.size() == 1 || data.length == 0)
                return palette.getFirst();

            int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
            long mask = (1L << bits) - 1;
            int value;
            if (spanning) {
                long bitIndex = (long) index * bits;
                int word = (int) (bitIndex >>> 6);
                int offset = (int) (bitIndex & 63);
                if (word >= data.length)
                    return AIR;

                long packed = data[word] >>> offset;
                if (offset + bits > 64 && word + 1 < data.length) {
                    packed |= data[word + 1] << (64 - offset);
                }

                value = (int) (packed & mask);
            } else {
                int perLong = 64 / bits;
                int word = index / perLong;
                if (word >= data.length)
                    return AIR;

                value = (int) ((data[word] >>> ((index % perLong) * bits)) & mask);
            }

            return value < palette.size() ? palette.get(value) : AIR;
        }
    }

    private static final class PaletteBuilder {
        private final List<String> names = new ArrayList<>(List.of(AIR));
        private final Map<String, Integer> ids = new HashMap<>(Map.of(AIR, 0));

        private int id(String name) {
            return ids.computeIfAbsent(name, key -> {
                names.add(key);
                return names.size() - 1;
            });
        }

        private List<String> names() {
            return names;
        }
    }
}
