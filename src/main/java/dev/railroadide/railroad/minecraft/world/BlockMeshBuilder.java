package dev.railroadide.railroad.minecraft.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns a {@link BlockVolume} into coloured quads, leaving out faces hidden behind solid neighbours so a whole chunk
 * stays light enough to draw. Quads are grouped by their shaded colour so each group can be drawn as one mesh.
 */
public final class BlockMeshBuilder {
    private static final float SMALL_INSET = 0.3F;
    private static final float SMALL_HEIGHT = 0.8F;
    private static final float FLAT_HEIGHT = 0.125F;

    private BlockMeshBuilder() {
    }

    /**
     * A side of a block.
     */
    public enum Face {
        /**
         * The top, facing +y.
         */
        UP(0, 1, 0, 1.0),
        /**
         * The bottom, facing -y.
         */
        DOWN(0, -1, 0, 0.5),
        /**
         * The side facing -z.
         */
        NORTH(0, 0, -1, 0.8),
        /**
         * The side facing +z.
         */
        SOUTH(0, 0, 1, 0.8),
        /**
         * The side facing -x.
         */
        WEST(-1, 0, 0, 0.65),
        /**
         * The side facing +x.
         */
        EAST(1, 0, 0, 0.65);

        private final int offsetX;
        private final int offsetY;
        private final int offsetZ;
        private final double shade;

        Face(int offsetX, int offsetY, int offsetZ, double shade) {
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.offsetZ = offsetZ;
            this.shade = shade;
        }

        /**
         * Returns how bright this side is drawn compared with the top, which gives blocks depth without lighting.
         *
         * @return a factor from 0 to 1
         */
        public double shade() {
            return shade;
        }
    }

    /**
     * The quads of one colour.
     *
     * @param argb the shaded colour, where an alpha below 255 marks a see-through part
     * @param points the corner positions as x, y, z triples, four corners per quad, in block units with y up
     * @param triangles corner indices, three per triangle and two triangles per quad
     */
    public record MeshPart(int argb, float[] points, int[] triangles) {
        /**
         * Returns the number of quads in this part.
         *
         * @return the quad count
         */
        public int quadCount() {
            return triangles.length / 6;
        }
    }

    /**
     * Builds the visible quads of every block at or below a height.
     *
     * @param volume the blocks to draw
     * @param maxY the highest relative layer to include, which cuts the volume open to show what is inside; layers
     *            above it are treated as air
     * @return one part per colour
     */
    public static List<MeshPart> build(BlockVolume volume, int maxY) {
        int top = Math.min(maxY, volume.sizeY() - 1);
        Map<Integer, PartBuilder> parts = new LinkedHashMap<>();
        Map<String, Style> styles = new HashMap<>();
        for (int y = 0; y <= top; y++) {
            for (int z = 0; z < volume.sizeZ(); z++) {
                for (int x = 0; x < volume.sizeX(); x++) {
                    String block = volume.blockAt(x, y, z);
                    Style style = styles.computeIfAbsent(block, Style::of);
                    if (style.invisible())
                        continue;

                    addBlock(volume, top, x, y, z, block, style, styles, parts);
                }
            }
        }

        List<MeshPart> result = new ArrayList<>(parts.size());
        parts.forEach((argb, part) -> result.add(part.build(argb)));
        return result;
    }

    private static void addBlock(
        BlockVolume volume,
        int top,
        int x,
        int y,
        int z,
        String block,
        Style style,
        Map<String, Style> styles,
        Map<Integer, PartBuilder> parts
    ) {
        BlockColors.Shape shape = style.shape();
        float minX = x;
        float minY = y;
        float minZ = z;
        float maxX = x + 1;
        float maxY = y + 1;
        float maxZ = z + 1;
        if (shape == BlockColors.Shape.SMALL) {
            minX += SMALL_INSET;
            minZ += SMALL_INSET;
            maxX -= SMALL_INSET;
            maxZ -= SMALL_INSET;
            maxY = y + SMALL_HEIGHT;
        } else if (shape == BlockColors.Shape.FLAT) {
            maxY = y + FLAT_HEIGHT;
        }

        for (Face face : Face.values()) {
            if (shape == BlockColors.Shape.FULL && isHidden(volume, top, x, y, z, face, block, style, styles))
                continue;

            int shaded = shade(style.argb(), face.shade());
            parts.computeIfAbsent(shaded, _ -> new PartBuilder()).addQuad(face, minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    private static boolean isHidden(
        BlockVolume volume,
        int top,
        int x,
        int y,
        int z,
        Face face,
        String block,
        Style style,
        Map<String, Style> styles
    ) {
        int neighbourY = y + face.offsetY;
        if (neighbourY > top)
            return false;

        String neighbour = volume.blockAt(x + face.offsetX, neighbourY, z + face.offsetZ);
        Style neighbourStyle = styles.computeIfAbsent(neighbour, Style::of);
        if (neighbourStyle.invisible())
            return false;

        if (!neighbourStyle.seeThrough())
            return true;

        return style.seeThrough() && neighbour.equals(block);
    }

    private static int shade(int argb, double factor) {
        int red = (int) Math.round(((argb >> 16) & 0xFF) * factor);
        int green = (int) Math.round(((argb >> 8) & 0xFF) * factor);
        int blue = (int) Math.round((argb & 0xFF) * factor);
        return (argb & 0xFF000000) | (red << 16) | (green << 8) | blue;
    }

    private record Style(boolean invisible, boolean seeThrough, BlockColors.Shape shape, int argb) {
        private static Style of(String block) {
            return new Style(BlockColors.isInvisible(block), BlockColors.isSeeThrough(block), BlockColors.shape(block),
                BlockColors.argb(block));
        }
    }

    private static final class PartBuilder {
        private float[] points = new float[48];
        private int[] triangles = new int[24];
        private int pointCount;
        private int triangleCount;

        private void addQuad(Face face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
            float[] corners = switch (face) {
                case UP -> new float[]{minX, maxY, minZ, minX, maxY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ};

                case DOWN -> new float[]{minX, minY, minZ, maxX, minY, minZ, maxX, minY, maxZ, minX, minY, maxZ};

                case NORTH -> new float[]{minX, minY, minZ, minX, maxY, minZ, maxX, maxY, minZ, maxX, minY, minZ};

                case SOUTH -> new float[]{minX, minY, maxZ, maxX, minY, maxZ, maxX, maxY, maxZ, minX, maxY, maxZ};

                case WEST -> new float[]{minX, minY, minZ, minX, minY, maxZ, minX, maxY, maxZ, minX, maxY, minZ};

                case EAST -> new float[]{maxX, minY, minZ, maxX, maxY, minZ, maxX, maxY, maxZ, maxX, minY, maxZ};
            };

            int first = pointCount / 3;
            if (pointCount + corners.length > points.length) {
                points = Arrays.copyOf(points, points.length * 2);
            }

            System.arraycopy(corners, 0, points, pointCount, corners.length);
            pointCount += corners.length;
            if (triangleCount + 6 > triangles.length) {
                triangles = Arrays.copyOf(triangles, triangles.length * 2);
            }

            int[] quad = {first, first + 1, first + 2, first, first + 2, first + 3};

            System.arraycopy(quad, 0, triangles, triangleCount, quad.length);
            triangleCount += quad.length;
        }

        private MeshPart build(int argb) {
            return new MeshPart(argb, Arrays.copyOf(points, pointCount), Arrays.copyOf(triangles, triangleCount));
        }
    }
}
