package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Map;
import java.util.Optional;

/**
 * Aesthetic decay (R2.14), for villages whose {@link Style} allows it: day by day a few stones of
 * their buildings turn mossy or cracked, as an old village's do. Only the look changes: a worn block
 * is still the building's (repairs leave it be), and nothing ever falls down.
 */
public final class Weathering {

    /** Blocks of one building looked at per village per day. */
    public static final int TRIES_PER_DAY = 8;
    /** Percent of the blocks looked at that wear. */
    public static final int WEAR_PERCENT = 25;

    /** What stone turns into as it wears: mossy, or cracked for the bricks that crack. */
    private static final Map<String, String> WORN = Map.ofEntries(
            Map.entry("cobblestone", "mossy_cobblestone"),
            Map.entry("cobblestone_stairs", "mossy_cobblestone_stairs"),
            Map.entry("cobblestone_slab", "mossy_cobblestone_slab"),
            Map.entry("cobblestone_wall", "mossy_cobblestone_wall"),
            Map.entry("stone_bricks", "cracked_stone_bricks"),
            Map.entry("stone_brick_stairs", "mossy_stone_brick_stairs"),
            Map.entry("stone_brick_slab", "mossy_stone_brick_slab"),
            Map.entry("stone_brick_wall", "mossy_stone_brick_wall"),
            Map.entry("deepslate_bricks", "cracked_deepslate_bricks"),
            Map.entry("polished_blackstone_bricks", "cracked_polished_blackstone_bricks"));

    private Weathering() {
    }

    /** What {@code block} wears into, if it wears; {@code noise} decides whether it does now. */
    public static Optional<ResourceId> worn(ResourceId block, long noise) {
        if (!block.namespace().equals("minecraft") || !WORN.containsKey(block.path())
                || Math.floorMod(noise, 100) >= WEAR_PERCENT) {
            return Optional.empty();
        }
        return Optional.of(ResourceId.of("minecraft", WORN.get(block.path())));
    }

    /** Whether {@code block} ever wears. */
    public static boolean wears(ResourceId block) {
        return block.namespace().equals("minecraft") && WORN.containsKey(block.path());
    }
}
