package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What one of a village's people gives a friend now and then (reciprocity): something of their
 * trade or office, made by their hands; a flower if they have none.
 */
public final class Keepsakes {

    /** A friend gives a keepsake at most once in this many days. */
    public static final long EVERY_DAYS = 7;
    /** A spouse gives one at most once in this many days. */
    public static final long EVERY_DAYS_WED = 3;

    /** {@code count} of {@code item}. */
    public record Keepsake(ResourceId item, int count) {

        public Keepsake {
            Objects.requireNonNull(item, "item");
            if (count <= 0) {
                throw new IllegalArgumentException("a keepsake is something: " + count);
            }
        }
    }

    private static final Map<String, Keepsake> OF = Map.ofEntries(
            entry("minecraft:farmer", "minecraft:bread", 3),
            entry("minecraft:fisherman", "minecraft:cooked_cod", 2),
            entry("minecraft:shepherd", "minecraft:white_wool", 4),
            entry("minecraft:fletcher", "minecraft:arrow", 8),
            entry("minecraft:librarian", "minecraft:book", 1),
            entry("minecraft:cartographer", "minecraft:map", 1),
            entry("minecraft:cleric", "minecraft:honey_bottle", 1),
            entry("minecraft:armorer", "minecraft:iron_nugget", 6),
            entry("minecraft:weaponsmith", "minecraft:iron_nugget", 6),
            entry("minecraft:toolsmith", "minecraft:iron_nugget", 6),
            entry("minecraft:butcher", "minecraft:cooked_porkchop", 2),
            entry("minecraft:leatherworker", "minecraft:leather", 3),
            entry("minecraft:mason", "minecraft:bricks", 4),
            entry("citymustgrow:guard", "minecraft:arrow", 4),
            entry("citymustgrow:archer", "minecraft:arrow", 8),
            entry("citymustgrow:heavy_guard", "minecraft:iron_nugget", 4),
            entry("citymustgrow:spotter", "minecraft:spyglass", 1),
            entry("citymustgrow:cleric", "minecraft:honey_bottle", 1),
            entry("citymustgrow:builder", "minecraft:oak_planks", 8),
            entry("citymustgrow:woodcutter", "minecraft:oak_log", 4),
            entry("citymustgrow:farmer", "minecraft:wheat", 6),
            entry("citymustgrow:miner", "minecraft:coal", 4),
            entry("citymustgrow:caravaneer", "minecraft:apple", 3),
            entry("citymustgrow:settler", "minecraft:oak_sapling", 2),
            // The mod's own trades (decision oficios-proprios).
            entry("citymustgrow:baker", "minecraft:bread", 2),
            entry("citymustgrow:innkeeper", "minecraft:cooked_beef", 2),
            entry("citymustgrow:bard", "minecraft:paper", 1),
            entry("citymustgrow:hunter", "minecraft:rabbit_hide", 2),
            entry("citymustgrow:beekeeper", "minecraft:honey_bottle", 1),
            entry("citymustgrow:charcoal_burner", "minecraft:charcoal", 4));

    private static final Keepsake FLOWER = new Keepsake(ResourceId.parse("minecraft:poppy"), 1);
    private static final Keepsake CHILDS = new Keepsake(ResourceId.parse("minecraft:dandelion"), 1);

    private Keepsakes() {
    }

    private static Map.Entry<String, Keepsake> entry(String job, String item, int count) {
        return Map.entry(job, new Keepsake(ResourceId.parse(item), count));
    }

    /** What someone of {@code job} gives (a child, a flower it picked). */
    public static Keepsake of(Optional<ResourceId> job, boolean child) {
        if (child) {
            return CHILDS;
        }
        return job.map(found -> OF.getOrDefault(found.toString(), FLOWER)).orElse(FLOWER);
    }
}
