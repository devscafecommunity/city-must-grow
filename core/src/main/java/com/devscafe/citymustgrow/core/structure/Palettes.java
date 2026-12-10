package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.function.ToLongFunction;

/**
 * The palettes generated structures come in: one per wood, on a stone footing. They live here, in
 * Java, until the shapes they must cover are settled; then they move to data packs.
 */
public final class Palettes {

    /** The woods with planks, logs, stairs and a door of their own; the first is the default. */
    public static final List<String> WOODS = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
            "mangrove", "cherry");
    public static final String DEFAULT = WOODS.getFirst();

    private static final int PLANKS_PER_LOG = 4;

    private Palettes() {
    }

    public static Optional<Palette> find(String key) {
        return WOODS.contains(key) ? Optional.of(wood(key)) : Optional.empty();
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

    private static Palette wood(String wood) {
        var blocks = new EnumMap<Role, ResourceId>(Role.class);
        var planks = vanilla(wood + "_planks");
        blocks.put(Role.PLINTH, vanilla("cobblestone"));
        blocks.put(Role.FLOOR, planks);
        blocks.put(Role.WALL, planks);
        blocks.put(Role.POST, vanilla(wood + "_log"));
        // Bark, not the wall's flat plank grain: the eaves/ridge zone reads as its
        // own storey instead of a straight continuation of the wall below it.
        blocks.put(Role.GABLE, vanilla(wood + "_log"));
        blocks.put(Role.ROOF, vanilla(wood + "_stairs"));
        // A capstone distinct from both the wood above and the cobblestone footing
        // below: the roof's ridge line reads as a built element, not a wall extension.
        blocks.put(Role.RIDGE, vanilla("stone_bricks"));
        blocks.put(Role.DOOR_LOWER, vanilla(wood + "_door"));
        blocks.put(Role.DOOR_UPPER, vanilla(wood + "_door"));
        // White: the village's look gives beds its own colour.
        blocks.put(Role.BED_HEAD, vanilla("white_bed"));
        blocks.put(Role.BED_FOOT, vanilla("white_bed"));
        blocks.put(Role.LIGHT, vanilla("torch"));
        return new Palette(wood, blocks);
    }

    private static ResourceId vanilla(String path) {
        return ResourceId.of(ResourceId.DEFAULT_NAMESPACE, path);
    }
}
