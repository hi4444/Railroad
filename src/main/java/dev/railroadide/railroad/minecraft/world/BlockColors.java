package dev.railroadide.railroad.minecraft.world;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Picks a colour and a rough shape for a block from its name. Minecraft's textures are not bundled, so blocks are drawn
 * as flat colours close to how they look in game; blocks not listed get a colour from words in their name.
 */
public final class BlockColors {
    private static final Set<String> INVISIBLE = Set.of("air", "cave_air", "void_air", "barrier", "structure_void",
        "light", "moving_piston");
    private static final Map<String, Integer> EXACT = Map.ofEntries(
        Map.entry("stone", 0xFF7D7D7D),
        Map.entry("granite", 0xFF9A6B57),
        Map.entry("polished_granite", 0xFF9C6A55),
        Map.entry("diorite", 0xFFBCBCBC),
        Map.entry("polished_diorite", 0xFFC3C3C5),
        Map.entry("andesite", 0xFF888889),
        Map.entry("polished_andesite", 0xFF848786),
        Map.entry("deepslate", 0xFF505053),
        Map.entry("cobbled_deepslate", 0xFF4D4D50),
        Map.entry("tuff", 0xFF6C6D66),
        Map.entry("calcite", 0xFFDFE0DC),
        Map.entry("bedrock", 0xFF555555),
        Map.entry("cobblestone", 0xFF7A7A7A),
        Map.entry("mossy_cobblestone", 0xFF6E7A5E),
        Map.entry("grass_block", 0xFF7CBD6B),
        Map.entry("dirt", 0xFF866043),
        Map.entry("coarse_dirt", 0xFF77553B),
        Map.entry("rooted_dirt", 0xFF90674C),
        Map.entry("podzol", 0xFF5B3F18),
        Map.entry("mycelium", 0xFF6F6365),
        Map.entry("dirt_path", 0xFF947A41),
        Map.entry("farmland", 0xFF5D3A1D),
        Map.entry("mud", 0xFF3C393D),
        Map.entry("clay", 0xFFA0A6B3),
        Map.entry("gravel", 0xFF837F7E),
        Map.entry("sand", 0xFFDBCFA3),
        Map.entry("red_sand", 0xFFBE6621),
        Map.entry("sandstone", 0xFFD8CB9B),
        Map.entry("red_sandstone", 0xFFBA631D),
        Map.entry("snow", 0xFFF9FEFE),
        Map.entry("snow_block", 0xFFF9FEFE),
        Map.entry("powder_snow", 0xFFF8FDFD),
        Map.entry("ice", 0xB091B7FD),
        Map.entry("packed_ice", 0xFF8DB4FA),
        Map.entry("blue_ice", 0xFF74A8FD),
        Map.entry("water", 0xA03F76E4),
        Map.entry("bubble_column", 0xA03F76E4),
        Map.entry("lava", 0xFFCF5A10),
        Map.entry("magma_block", 0xFF8E3F1F),
        Map.entry("obsidian", 0xFF0F0B19),
        Map.entry("crying_obsidian", 0xFF210A3C),
        Map.entry("netherrack", 0xFF6F3634),
        Map.entry("soul_sand", 0xFF513E32),
        Map.entry("soul_soil", 0xFF4B3A2E),
        Map.entry("basalt", 0xFF4F4F55),
        Map.entry("blackstone", 0xFF2A2328),
        Map.entry("glowstone", 0xFFAB8654),
        Map.entry("end_stone", 0xFFDBDE9E),
        Map.entry("purpur_block", 0xFFA97DA9),
        Map.entry("prismarine", 0xFF63A29B),
        Map.entry("sea_lantern", 0xFFACC7BE),
        Map.entry("sponge", 0xFFC3C04A),
        Map.entry("bookshelf", 0xFF755E3B),
        Map.entry("crafting_table", 0xFF7A5A36),
        Map.entry("furnace", 0xFF6E6E6E),
        Map.entry("chest", 0xFF9C6E27),
        Map.entry("barrel", 0xFF86643A),
        Map.entry("tnt", 0xFFB23D2B),
        Map.entry("pumpkin", 0xFFC57618),
        Map.entry("melon", 0xFF6F9126),
        Map.entry("hay_block", 0xFFA68B0C),
        Map.entry("cactus", 0xFF5B8C2E),
        Map.entry("bamboo", 0xFF5E8A23),
        Map.entry("sugar_cane", 0xFF95C165),
        Map.entry("kelp", 0xFF4F8C2E),
        Map.entry("seagrass", 0xFF3B8C2E),
        Map.entry("moss_block", 0xFF596E2D),
        Map.entry("dripstone_block", 0xFF866B5C),
        Map.entry("pointed_dripstone", 0xFF866B5C),
        Map.entry("amethyst_block", 0xFF8662BF),
        Map.entry("budding_amethyst", 0xFF84609E),
        Map.entry("bricks", 0xFF976253),
        Map.entry("stone_bricks", 0xFF7A797A),
        Map.entry("mossy_stone_bricks", 0xFF737964),
        Map.entry("nether_bricks", 0xFF2C1519),
        Map.entry("quartz_block", 0xFFECE6DF),
        Map.entry("iron_block", 0xFFDCDCDC),
        Map.entry("gold_block", 0xFFF6D03D),
        Map.entry("diamond_block", 0xFF62DBD5),
        Map.entry("emerald_block", 0xFF2ACB57),
        Map.entry("lapis_block", 0xFF1F43A8),
        Map.entry("redstone_block", 0xFFAF1805),
        Map.entry("coal_block", 0xFF101010),
        Map.entry("copper_block", 0xFFC06C50),
        Map.entry("spawner", 0xFF243444),
        Map.entry("torch", 0xFFFFD86B),
        Map.entry("wall_torch", 0xFFFFD86B),
        Map.entry("lantern", 0xFFE2A44D),
        Map.entry("cobweb", 0xC0E4E8EA),
        Map.entry("rail", 0xFF7F7468),
        Map.entry("short_grass", 0xFF6FA84F),
        Map.entry("grass", 0xFF6FA84F),
        Map.entry("tall_grass", 0xFF6FA84F),
        Map.entry("fern", 0xFF5F9A43),
        Map.entry("large_fern", 0xFF5F9A43),
        Map.entry("dead_bush", 0xFF8A6630),
        Map.entry("vine", 0xFF3F7A23),
        Map.entry("lily_pad", 0xFF208030),
        Map.entry("glow_lichen", 0xFF708079));
    private static final List<String> DYES = List.of("light_gray", "light_blue", "white", "orange", "magenta",
        "yellow", "lime", "pink", "gray", "cyan", "purple", "blue", "brown", "green", "red", "black");
    private static final Map<String, Integer> DYE_COLORS = Map.ofEntries(
        Map.entry("white", 0xFFE9ECEC), Map.entry("orange", 0xFFF07613), Map.entry("magenta", 0xFFBD44B3),
        Map.entry("light_blue", 0xFF3AAFD9), Map.entry("yellow", 0xFFF8C527), Map.entry("lime", 0xFF70B919),
        Map.entry("pink", 0xFFED8DAC), Map.entry("gray", 0xFF3E4447), Map.entry("light_gray", 0xFF8E8E86),
        Map.entry("cyan", 0xFF158991), Map.entry("purple", 0xFF792AAC), Map.entry("blue", 0xFF35399D),
        Map.entry("brown", 0xFF724728), Map.entry("green", 0xFF546D1B), Map.entry("red", 0xFFA12722),
        Map.entry("black", 0xFF141519));
    private static final List<String> SMALL_WORDS = List.of("flower", "tulip", "orchid", "allium", "bluet", "daisy",
        "dandelion", "poppy", "cornflower", "lily_of_the_valley", "rose", "sapling", "mushroom", "grass", "fern",
        "bush", "torch", "lantern", "sugar_cane", "kelp", "seagrass", "vine", "lichen", "roots", "sprouts", "cobweb",
        "button", "lever", "sign", "banner", "candle", "pickle", "dripstone", "amethyst_bud", "amethyst_cluster",
        "chain", "rod", "head", "skull", "pot", "wheat", "carrots", "potatoes", "beetroots", "stem", "berry",
        "coral", "dead_bush", "bamboo", "hanging_roots", "spore_blossom", "azalea", "frogspawn");
    private static final List<String> FLAT_WORDS = List.of("carpet", "rail", "pressure_plate", "lily_pad", "snow",
        "redstone_wire", "repeater", "comparator", "trapdoor", "daylight_detector", "moss_carpet", "pink_petals");

    private BlockColors() {
    }

    /**
     * The rough shape a block is drawn with.
     */
    public enum Shape {
        /**
         * A full cube that hides the faces of cubes next to it.
         */
        FULL,
        /**
         * A thin, centred box for plants, torches and other small decorations.
         */
        SMALL,
        /**
         * A low slab on the floor for carpets, rails, snow layers and similar.
         */
        FLAT
    }

    /**
     * Tells whether a block is drawn at all.
     *
     * @param blockName the block name, with or without its namespace
     * @return true for air and other blocks that have no visible body
     */
    public static boolean isInvisible(String blockName) {
        return INVISIBLE.contains(path(blockName));
    }

    /**
     * Tells whether blocks behind this one can be seen through it, so their faces must still be drawn.
     *
     * @param blockName the block name, with or without its namespace
     * @return true for see-through blocks and blocks that do not fill their space
     */
    public static boolean isSeeThrough(String blockName) {
        String path = path(blockName);
        return isInvisible(path) || shape(path) != Shape.FULL || (argb(path) >>> 24) < 0xFF || path.contains("glass")
            || path.contains("leaves") || path.endsWith("_slab") || path.endsWith("_stairs") || path.endsWith("_fence")
            || path.endsWith("_wall") || path.endsWith("_door") || path.endsWith("_bars") || path.endsWith("_pane");
    }

    /**
     * Returns the shape a block is drawn with.
     *
     * @param blockName the block name, with or without its namespace
     * @return the block's shape
     */
    public static Shape shape(String blockName) {
        String path = path(blockName);
        if (path.equals("powder_snow") || path.endsWith("_block") || path.endsWith("_planks") || path.endsWith("_log")
            || path.endsWith("crimson_stem") || path.endsWith("warped_stem"))
            return Shape.FULL;

        for (String word : FLAT_WORDS) {
            if (path.contains(word))
                return Shape.FLAT;
        }

        for (String word : SMALL_WORDS) {
            if (path.contains(word) && !path.equals("grass_block") && !path.contains("mushroom_block")
                && !path.contains("dripstone_block"))
                return Shape.SMALL;
        }

        return Shape.FULL;
    }

    /**
     * Returns the colour a block is drawn with.
     *
     * @param blockName the block name, with or without its namespace
     * @return the colour as ARGB, where an alpha below 255 marks a see-through block
     */
    public static int argb(String blockName) {
        String path = path(blockName);
        Integer exact = EXACT.get(path);
        if (exact != null)
            return exact;

        for (String dye : DYES) {
            if (path.startsWith(dye + "_")) {
                int color = DYE_COLORS.get(dye);
                if (path.contains("glass"))
                    return (color & 0x00FFFFFF) | 0x90000000;

                return path.contains("terracotta") ? darken(color, 0.7) : color;
            }
        }

        if (path.contains("glass"))
            return 0x70C8E6F0;

        if (path.contains("leaves"))
            return path.contains("cherry") ? 0xFFE8A6C0 : path.contains("azalea") ? 0xFF5E7A2E : 0xFF4A8A2E;

        if (path.contains("_ore"))
            return path.startsWith("deepslate") ? 0xFF55555A : path.startsWith("nether") ? 0xFF7A3A35 : 0xFF808080;

        if (path.contains("terracotta"))
            return 0xFF985E43;

        if (path.contains("concrete") || path.contains("wool"))
            return 0xFFDDDDDD;

        String wood = woodType(path);
        if (wood != null)
            return woodColor(wood, path.contains("log") || path.contains("wood") || path.contains("stem")
                || path.contains("hyphae"));

        if (path.contains("deepslate"))
            return 0xFF505053;

        if (path.contains("sandstone"))
            return 0xFFD8CB9B;

        if (path.contains("brick"))
            return 0xFF8A6A5E;

        if (path.contains("copper"))
            return path.contains("oxidized")
                ? 0xFF52A385
                : path.contains("weathered")
                    ? 0xFF6C9A6A
                    : path.contains("exposed") ? 0xFFA17E68 : 0xFFC06C50;

        if (path.contains("stone") || path.contains("cobble"))
            return 0xFF7D7D7D;

        if (path.contains("quartz"))
            return 0xFFE8E2DA;

        if (path.contains("prismarine"))
            return 0xFF63A29B;

        if (path.contains("blackstone"))
            return 0xFF2A2328;

        if (path.contains("purpur"))
            return 0xFFA97DA9;

        return fallback(path);
    }

    private static String woodType(String path) {
        for (String wood : List.of("dark_oak", "pale_oak", "oak", "spruce", "birch", "jungle", "acacia", "mangrove",
            "cherry", "bamboo", "crimson", "warped")) {
            if (path.startsWith(wood + "_") || path.startsWith("stripped_" + wood + "_"))
                return wood;
        }

        return null;
    }

    private static int woodColor(String wood, boolean bark) {
        return switch (wood) {
            case "spruce" -> bark ? 0xFF3B2611 : 0xFF735531;
            case "birch" -> bark ? 0xFFD8D7D2 : 0xFFC0AF79;
            case "jungle" -> bark ? 0xFF554619 : 0xFFA07351;
            case "acacia" -> bark ? 0xFF676157 : 0xFFA85A32;
            case "dark_oak" -> bark ? 0xFF3C2E1A : 0xFF42291A;
            case "pale_oak" -> bark ? 0xFF5A5350 : 0xFFE3D9D6;
            case "mangrove" -> bark ? 0xFF54432B : 0xFF763631;
            case "cherry" -> bark ? 0xFF35212A : 0xFFE3B3AD;
            case "bamboo" -> 0xFFC2AF52;
            case "crimson" -> bark ? 0xFF5C1919 : 0xFF653046;
            case "warped" -> bark ? 0xFF3A3A4D : 0xFF2B6963;
            default -> bark ? 0xFF6D5533 : 0xFFA2834F;
        };
    }

    private static int darken(int argb, double factor) {
        int red = (int) (((argb >> 16) & 0xFF) * factor);
        int green = (int) (((argb >> 8) & 0xFF) * factor);
        int blue = (int) ((argb & 0xFF) * factor);
        return (argb & 0xFF000000) | (red << 16) | (green << 8) | blue;
    }

    private static int fallback(String path) {
        int hash = path.hashCode();
        int red = 0x60 + (hash & 0x5F);
        int green = 0x60 + ((hash >> 8) & 0x5F);
        int blue = 0x60 + ((hash >> 16) & 0x5F);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    private static String path(String blockName) {
        String lower = blockName.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        return colon < 0 ? lower : lower.substring(colon + 1);
    }
}
