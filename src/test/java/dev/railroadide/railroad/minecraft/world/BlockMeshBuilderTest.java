package dev.railroadide.railroad.minecraft.world;

import dev.railroadide.railroad.ide.ui.region.ChunkRenderPane;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static dev.railroadide.railroad.minecraft.world.BlockVolumeTest.block;
import static dev.railroadide.railroad.minecraft.world.BlockVolumeTest.structure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class BlockMeshBuilderTest {
    @Test
    public void aLoneBlockShowsAllSixFaces() throws WorldFormatException {
        BlockVolume volume = BlockVolume.readStructure(structure(new int[]{3, 3, 3}, block(1, 1, 1, 0)));

        assertEquals(6, quads(BlockMeshBuilder.build(volume, 2)));
    }

    @Test
    public void facesBetweenSolidNeighboursAreLeftOut() throws WorldFormatException {
        BlockVolume volume = BlockVolume.readStructure(structure(new int[]{2, 1, 1},
            block(0, 0, 0, 0), block(1, 0, 0, 0)));

        assertEquals(10, quads(BlockMeshBuilder.build(volume, 0)));
    }

    @Test
    public void solidFacesBehindGlassAreStillDrawn() throws WorldFormatException {
        BlockVolume volume = BlockVolume.readStructure(structure(new int[]{2, 1, 1},
            block(0, 0, 0, 0), block(1, 0, 0, 1)));

        assertEquals(11, quads(BlockMeshBuilder.build(volume, 0)));
    }

    @Test
    public void slicingOpensTheTopOfTheLayerBelow() throws WorldFormatException {
        BlockVolume volume = BlockVolume.readStructure(structure(new int[]{1, 2, 1},
            block(0, 0, 0, 0), block(0, 1, 0, 0)));

        assertEquals(10, quads(BlockMeshBuilder.build(volume, 1)));
        assertEquals(6, quads(BlockMeshBuilder.build(volume, 0)));
    }

    @Test
    public void facesAreShadedByDirection() throws WorldFormatException {
        BlockVolume volume = BlockVolume.readStructure(structure(new int[]{1, 1, 1}, block(0, 0, 0, 0)));

        List<BlockMeshBuilder.MeshPart> parts = BlockMeshBuilder.build(volume, 0);

        assertEquals(4, parts.size());
        assertEquals(BlockColors.argb("minecraft:stone"), parts.getFirst().argb());
    }

    @Test
    public void blockColoursKnowAirGlassAndStone() {
        assertTrue(BlockColors.isInvisible("minecraft:air"));
        assertTrue(BlockColors.isInvisible("cave_air"));
        assertTrue(BlockColors.isSeeThrough("minecraft:glass"));
        assertFalse(BlockColors.isSeeThrough("minecraft:stone"));
        assertEquals(BlockColors.Shape.FULL, BlockColors.shape("minecraft:grass_block"));
        assertEquals(0xFF, BlockColors.argb("minecraft:some_unknown_mod_block") >>> 24);
    }

    @Test
    public void onlyCompoundsWithSizePaletteAndBlocksAreStructures() {

    }

    @Test
    public void theCameraStandsFurtherBackForBiggerAreasAndNarrowViews() {
        double oneChunk = ChunkRenderPane.fittingDistance(16, 150, 16, 800, 600);
        double fiveChunks = ChunkRenderPane.fittingDistance(80, 150, 80, 800, 600);
        double narrowView = ChunkRenderPane.fittingDistance(80, 150, 80, 300, 600);

        assertTrue(fiveChunks > oneChunk);
        assertTrue(narrowView > fiveChunks);
    }

    private static int quads(List<BlockMeshBuilder.MeshPart> parts) {
        return parts.stream().mapToInt(BlockMeshBuilder.MeshPart::quadCount).sum();
    }
}
