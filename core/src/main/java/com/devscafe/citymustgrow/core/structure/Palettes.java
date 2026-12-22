package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.function.ToLongFunction;

/**
 * The palettes generated structures come in: a base (one of the woods, or sandstone where no tree
 * grows) and a {@link Tier}, the richer the higher a village has risen. A palette's key is its
 * base, then its tier's mark ({@code spruce}, {@code spruce_stone}, {@code sandstone_brick}). They
 * live here, in Java, until the shapes they must cover are settled; then they move to data packs.
 */
public final class Palettes {

    /** How rich a palette is: what the walls are made of. */
    public enum Tier {
        /** Planks between log posts, as a hamlet builds. */
        WOOD(""),
        /** Stone walls under a wooden roof. */
        STONE("_stone"),
        /** Brick walls on dressed stone. */
        BRICK("_brick");

        private final String mark;

        Tier(String mark) {
            this.mark = mark;
        }

        /** What a village of this level builds in: wood up to a village, stone up to a walled town, then brick. */
        public static Tier of(int level) {
            return level <= 2 ? WOOD : level <= 4 ? STONE : BRICK;
        }
    }

    /** The woods with planks, logs, stairs and a door of their own; the first is the default. */
    public static final List<String> WOODS = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
            "mangrove", "cherry");
    /** What the desert builds in. */
    public static final String SANDSTONE = "sandstone";
    public static final String DEFAULT = WOODS.getFirst();

    private static final int PLANKS_PER_LOG = 4;

    private Palettes() {
    }

    public static Optional<Palette> find(String key) {
        for (var tier : List.of(Tier.BRICK, Tier.STONE, Tier.WOOD)) {
            if (!key.endsWith(tier.mark)) {
                continue;
            }
            var base = key.substring(0, key.length() - tier.mark.length());
            if (WOODS.contains(base)) {
                return Optional.of(wood(key, base, tier));
            }
            if (base.equals(SANDSTONE)) {
                return Optional.of(sandstone(key, tier));
            }
        }
        return Optional.empty();
    }

    /** The key of the palette of a base and a tier. */
    public static String key(String base, Tier tier) {
        return base + tier.mark;
    }

    /**
     * The palette a village builds in: the base of its landscape (its kin's, where it has no
     * buildings of its own; the village's style then swaps the wood for its own) in the tier of
     * its level.
     */
    public static String forVillage(Landscape landscape, int level) {
        return forVillage(landscape, Tier.of(level));
    }

    /**
     * The palette of the landscape's base in a tier chosen by something other than the village's
     * level: the pieces of a wall take the tier of the wall's style, so they match its stone.
     */
    public static String forVillage(Landscape landscape, Tier tier) {
        var base = switch (landscape.kin()) {
            case DESERT -> SANDSTONE;
            case TAIGA, SNOWY -> "spruce";
            case SAVANNA -> "acacia";
            default -> DEFAULT;
        };
        return key(base, tier);
    }

    /**
     * The palette a village's stock affords best: the wood it holds most of, logs counted as the
     * planks they give ({@link #DEFAULT} on ties and for an empty stock).
     */
    public static String forStock(ToLongFunction<ResourceId> held) {
        String best = DEFAULT;
        long most = 0;
        for (var wood : WOODS) {
            long planks = held.applyAsLong(vanilla(wood + "_planks"))
                    + PLANKS_PER_LOG * held.applyAsLong(vanilla(wood + "_log"));
            if (planks > most) {
                best = wood;
                most = planks;
            }
        }
        return best;
    }

    /** How rich the palette of {@code key} is; {@link Tier#WOOD} for a key that is no palette's. */
    public static Tier tier(String key) {
        return key.endsWith(Tier.BRICK.mark) ? Tier.BRICK : key.endsWith(Tier.STONE.mark) ? Tier.STONE : Tier.WOOD;
    }

    /** The colour of the rugs in a house of a wood: one that sets the boards off. */
    static String rug(String wood) {
        return switch (wood) {
            case "spruce", "dark_oak" -> "green";
            case "birch" -> "blue";
            case "jungle", "mangrove" -> "yellow";
            case "acacia" -> "cyan";
            case "cherry" -> "white";
            default -> "red";
        };
    }

    /** The three colours a house's rugs are taken from, its own first: a room's rug is one of them, by the seed. */
    static List<String> rugs(String colour) {
        return switch (colour) {
            case "green" -> List.of("green", "brown", "yellow");
            case "blue" -> List.of("blue", "light_gray", "cyan");
            case "yellow" -> List.of("yellow", "brown", "green");
            case "cyan" -> List.of("cyan", "light_gray", "orange");
            case "white" -> List.of("white", "pink", "gray");
            default -> List.of("red", "brown", "light_gray");
        };
    }

    /** The flower in a house's pots: of its rugs' colour. */
    static String flower(String colour) {
        return switch (colour) {
            case "green" -> "fern";
            case "blue" -> "cornflower";
            case "yellow" -> "dandelion";
            case "cyan" -> "allium";
            case "white" -> "oxeye_daisy";
            default -> "poppy";
        };
    }

    /** The wood a house of planks is roofed in, and its tables and seats are made of: dark where its walls are light, and the other dark one where they are dark. */
    static String roofWood(String wood) {
        return switch (wood) {
            case "spruce", "acacia", "mangrove", "cherry" -> "dark_oak";
            default -> "spruce";
        };
    }

    private static Palette wood(String key, String wood, Tier tier) {
        var blocks = new EnumMap<Role, ResourceId>(Role.class);
        var planks = vanilla(wood + "_planks");
        var log = vanilla(wood + "_log");
        var walls = switch (tier) {
            case WOOD -> planks;
            case STONE -> vanilla("cobblestone");
            case BRICK -> vanilla("bricks");
        };
        var frame = tier == Tier.BRICK ? vanilla("stone_bricks") : log;
        blocks.put(Role.PLINTH, tier == Tier.BRICK ? vanilla("stone_bricks") : vanilla("cobblestone"));
        blocks.put(Role.FLOOR, planks);
        blocks.put(Role.DECK, planks);
        blocks.put(Role.WALL, walls);
        // The foot of the walls is never what the walls are: a course of stone under wood, of dressed stone under stone.
        blocks.put(Role.BASE, tier == Tier.WOOD ? vanilla("cobblestone") : vanilla("stone_bricks"));
        blocks.put(Role.POST, frame);
        blocks.put(Role.BEAM, frame);
        // Over walls of stone or brick the gable is of wood, as the plains and the old towns build.
        blocks.put(Role.GABLE, planks);
        // Nor is the roof what the walls are: over a house of planks it is of another, darker wood (which costs
        // a hamlet no more than its own); over stone and brick, the landscape's wood sets it off already.
        blocks.put(Role.ROOF, vanilla((tier == Tier.WOOD ? roofWood(wood) : wood) + "_stairs"));
        // The ridge is a beam of the frame, laid along the top of the slopes.
        blocks.put(Role.RIDGE, frame);
        blocks.put(Role.CHIMNEY, tier == Tier.BRICK ? vanilla("bricks") : vanilla("stone_bricks"));
        blocks.put(Role.BUSH, vanilla(wood + "_leaves"));
        blocks.put(Role.STEP, vanilla(wood + "_stairs"));
        blocks.put(Role.SHUTTER, vanilla(roofWood(wood) + "_trapdoor"));
        blocks.put(Role.AWNING, blocks.get(Role.ROOF));
        // The planks of the roof's own wood, where a spire rises steeper than its stairs.
        blocks.put(Role.SHINGLE, vanilla((tier == Tier.WOOD ? roofWood(wood) : wood) + "_planks"));
        blocks.put(Role.LEDGE, vanilla((tier == Tier.WOOD ? wood : roofWood(wood)) + "_slab"));
        blocks.put(Role.RAIL, vanilla(wood + "_fence"));
        boolean rough = tier == Tier.WOOD;
        blocks.put(Role.MASONRY, vanilla(rough ? "cobblestone" : "stone_bricks"));
        blocks.put(Role.WEATHERED, vanilla(rough ? "mossy_cobblestone" : "mossy_stone_bricks"));
        blocks.put(Role.DRESSED, vanilla(rough ? "stone_bricks" : "smooth_stone"));
        blocks.put(Role.MASONRY_STAIR, vanilla(rough ? "cobblestone_stairs" : "stone_brick_stairs"));
        blocks.put(Role.CORBEL, vanilla(rough ? "cobblestone_stairs" : "stone_brick_stairs"));
        blocks.put(Role.MASONRY_SLAB, vanilla(rough ? "cobblestone_slab" : "stone_brick_slab"));
        blocks.put(Role.PARAPET, vanilla(rough ? "cobblestone_wall" : "stone_brick_wall"));
        blocks.put(Role.STAINED, vanilla(tier == Tier.BRICK ? "yellow_stained_glass_pane" : "white_stained_glass_pane"));
        blocks.put(Role.GATE, vanilla(wood + "_fence_gate"));
        blocks.put(Role.HATCH, vanilla(wood + "_trapdoor"));
        blocks.put(Role.PAVING, vanilla(switch (tier) {
            case WOOD -> "dirt_path";
            case STONE -> "cobblestone";
            case BRICK -> "stone_bricks";
        }));
        blocks.put(Role.TRACK, vanilla("dirt_path"));
        common(blocks);
        blocks.put(Role.LUMBER, log);
        blocks.put(Role.DOOR_LOWER, vanilla(wood + "_door"));
        blocks.put(Role.DOOR_UPPER, vanilla(wood + "_door"));
        furnish(blocks);
        // The rug in a colour that sets the boards off.
        // Tables and seats in the roof's darker wood, so they stand out from the boards they stand on.
        blocks.put(Role.TABLE, vanilla(roofWood(wood) + "_slab"));
        blocks.put(Role.SEAT, vanilla(roofWood(wood) + "_stairs"));
        var rugs = rugs(rug(wood));
        blocks.put(Role.CARPET, vanilla(rugs.get(0) + "_carpet"));
        blocks.put(Role.CARPET_B, vanilla(rugs.get(1) + "_carpet"));
        blocks.put(Role.CARPET_C, vanilla(rugs.get(2) + "_carpet"));
        blocks.put(Role.POT, vanilla("potted_" + flower(rug(wood))));
        blocks.put(Role.PARTITION, planks);
        blocks.put(Role.INNER_DOOR_LOWER, vanilla(wood + "_door"));
        blocks.put(Role.INNER_DOOR_UPPER, vanilla(wood + "_door"));
        blocks.put(Role.HOOD, blocks.get(Role.CHIMNEY));
        blocks.put(Role.SHELF, vanilla(wood + "_shelf"));
        return new Palette(key, blocks);
    }

    private static Palette sandstone(String key, Tier tier) {
        var blocks = new EnumMap<Role, ResourceId>(Role.class);
        var walls = switch (tier) {
            case WOOD -> vanilla("sandstone");
            case STONE -> vanilla("smooth_sandstone");
            case BRICK -> vanilla("white_terracotta");
        };
        blocks.put(Role.PLINTH, vanilla("sandstone"));
        blocks.put(Role.FLOOR, vanilla("smooth_sandstone"));
        // A flat roof has no gable to carry a porch: never asked for either.
        blocks.put(Role.DECK, vanilla("smooth_sandstone"));
        blocks.put(Role.WALL, walls);
        blocks.put(Role.BASE, vanilla("cut_sandstone"));
        // A flat roof has neither a chimney through it nor an overhang to shelter a bush: these are never asked for.
        blocks.put(Role.CHIMNEY, vanilla("sandstone"));
        blocks.put(Role.BUSH, vanilla("dead_bush"));
        blocks.put(Role.POST, vanilla("cut_sandstone"));
        blocks.put(Role.BEAM, tier == Tier.BRICK ? vanilla("orange_terracotta") : vanilla("cut_sandstone"));
        blocks.put(Role.GABLE, walls);
        blocks.put(Role.ROOF, vanilla("sandstone_stairs"));
        blocks.put(Role.RIDGE, vanilla("smooth_sandstone"));
        blocks.put(Role.STEP, vanilla("sandstone_stairs"));
        blocks.put(Role.SHUTTER, vanilla("jungle_trapdoor"));
        blocks.put(Role.AWNING, vanilla("sandstone_stairs"));
        // The desert builds flat: never asked for, there for a roof that would rise all the same.
        blocks.put(Role.SHINGLE, vanilla("sandstone"));
        blocks.put(Role.LEDGE, vanilla("smooth_sandstone_slab"));
        blocks.put(Role.RAIL, vanilla("jungle_fence"));
        blocks.put(Role.MASONRY, vanilla(tier == Tier.WOOD ? "sandstone" : "cut_sandstone"));
        // No moss in the desert: the water wears sandstone smooth.
        blocks.put(Role.WEATHERED, vanilla("smooth_sandstone"));
        blocks.put(Role.DRESSED, vanilla(tier == Tier.WOOD ? "cut_sandstone" : "chiseled_sandstone"));
        blocks.put(Role.MASONRY_STAIR, vanilla("sandstone_stairs"));
        blocks.put(Role.CORBEL, vanilla("smooth_sandstone_stairs"));
        blocks.put(Role.MASONRY_SLAB, vanilla("sandstone_slab"));
        blocks.put(Role.PARAPET, vanilla("sandstone_wall"));
        blocks.put(Role.STAINED, vanilla("yellow_stained_glass_pane"));
        blocks.put(Role.GATE, vanilla("jungle_fence_gate"));
        blocks.put(Role.HATCH, vanilla("jungle_trapdoor"));
        blocks.put(Role.PAVING, vanilla("smooth_sandstone"));
        // Where no grass grows a track is trodden all the same: the path is what a shovel leaves on any soil.
        blocks.put(Role.TRACK, vanilla("dirt_path"));
        common(blocks);
        // The desert's stalls are shaded in its own colours.
        blocks.put(Role.CANOPY, vanilla("orange_wool"));
        blocks.put(Role.STRIPE, vanilla("yellow_wool"));
        // What little timber the desert has comes from where its doors do.
        blocks.put(Role.LUMBER, vanilla("jungle_log"));
        blocks.put(Role.DOOR_LOWER, vanilla("jungle_door"));
        blocks.put(Role.DOOR_UPPER, vanilla("jungle_door"));
        furnish(blocks);
        blocks.put(Role.TABLE, vanilla("jungle_slab"));
        blocks.put(Role.SEAT, vanilla("sandstone_stairs"));
        blocks.put(Role.CARPET, vanilla("red_carpet"));
        blocks.put(Role.CARPET_B, vanilla("orange_carpet"));
        blocks.put(Role.CARPET_C, vanilla("cyan_carpet"));
        blocks.put(Role.POT, vanilla("potted_dead_bush"));
        blocks.put(Role.PARTITION, vanilla("cut_sandstone"));
        blocks.put(Role.INNER_DOOR_LOWER, vanilla("jungle_door"));
        blocks.put(Role.INNER_DOOR_UPPER, vanilla("jungle_door"));
        blocks.put(Role.HOOD, vanilla("cut_sandstone"));
        blocks.put(Role.SHELF, vanilla("jungle_shelf"));
        // The desert builds flat.
        return new Palette(key, blocks, true);
    }

    /** What every palette shares: the stores, the lights, the bells and the fields are the same in any landscape. */
    private static void common(EnumMap<Role, ResourceId> blocks) {
        blocks.put(Role.LANTERN, vanilla("lantern"));
        blocks.put(Role.BARREL, vanilla("barrel"));
        blocks.put(Role.HAY, vanilla("hay_block"));
        blocks.put(Role.BELL, vanilla("bell"));
        blocks.put(Role.FARMLAND, vanilla("farmland"));
        blocks.put(Role.WATER, vanilla("water"));
        blocks.put(Role.CROP, vanilla("wheat"));
        blocks.put(Role.COMPOSTER, vanilla("composter"));
        blocks.put(Role.CANOPY, vanilla("red_wool"));
        blocks.put(Role.STRIPE, vanilla("white_wool"));
        // A workstation is the same block in any landscape: it is what makes the trade.
        blocks.put(Role.FLETCHING_TABLE, vanilla("fletching_table"));
        blocks.put(Role.SMITHING_TABLE, vanilla("smithing_table"));
        blocks.put(Role.BLAST_FURNACE, vanilla("blast_furnace"));
        blocks.put(Role.GRINDSTONE, vanilla("grindstone"));
        blocks.put(Role.SMOKER, vanilla("smoker"));
        blocks.put(Role.CAULDRON, vanilla("cauldron"));
        blocks.put(Role.STONECUTTER, vanilla("stonecutter"));
        blocks.put(Role.LOOM, vanilla("loom"));
        blocks.put(Role.BUILDERS_TABLE, ResourceId.of(com.devscafe.citymustgrow.api.CityMustGrowApi.MOD_ID, "builders_table"));
        blocks.put(Role.CRAFTING_TABLE, vanilla("crafting_table"));
        blocks.put(Role.FURNACE, vanilla("furnace"));
        blocks.put(Role.TARGET, vanilla("target"));
        blocks.put(Role.ANVIL, vanilla("anvil"));
        blocks.put(Role.CHAIN, vanilla("iron_chain"));
        // The mod's own trades work at the mod's own blocks: none is a vanilla job site.
        blocks.put(Role.BAKERS_OVEN, own("bakers_oven"));
        blocks.put(Role.ALE_CASK, own("ale_cask"));
        blocks.put(Role.MUSIC_STAND, own("music_stand"));
        blocks.put(Role.HUNTERS_RACK, own("hunters_rack"));
        blocks.put(Role.BEE_SKEP, own("bee_skep"));
        blocks.put(Role.CHARCOAL_KILN, own("charcoal_kiln"));
        blocks.put(Role.SADDLE_RACK, own("saddle_rack"));
        blocks.put(Role.SMITHS_FORGE, own("forge"));
        blocks.put(Role.SMITHS_ANVIL, own("smiths_anvil"));
        blocks.put(Role.QUENCH_TUB, own("quench_tub"));
        blocks.put(Role.GRINDING_WHEEL, own("grinding_wheel"));
        blocks.put(Role.ARMOURERS_BENCH, own("armourers_bench"));
    }

    private static ResourceId own(String path) {
        return ResourceId.of(com.devscafe.citymustgrow.api.CityMustGrowApi.MOD_ID, path);
    }

    private static void furnish(EnumMap<Role, ResourceId> blocks) {
        blocks.put(Role.WINDOW, vanilla("glass_pane"));
        // White: the village's look gives beds its own colour.
        blocks.put(Role.BED_HEAD, vanilla("white_bed"));
        blocks.put(Role.BED_FOOT, vanilla("white_bed"));
        blocks.put(Role.LIGHT, vanilla("torch"));
        // What furnishes a room and is the same in any landscape. None is a job site.
        blocks.put(Role.CHEST, vanilla("chest"));
        blocks.put(Role.HEARTH, vanilla("campfire"));
        blocks.put(Role.BOOKSHELF, vanilla("bookshelf"));
        // Stores no villager takes for a job site, as a barrel is the fisher's: a boarded crate, and a keg of dark staves.
        blocks.put(Role.CRATE, vanilla("note_block"));
        blocks.put(Role.KEG, vanilla("spruce_log"));
        blocks.put(Role.LAMP, vanilla("lantern"));
    }

    private static ResourceId vanilla(String path) {
        return ResourceId.of(ResourceId.DEFAULT_NAMESPACE, path);
    }
}
