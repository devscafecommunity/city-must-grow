package com.devscafe.citymustgrow.core.craft;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.TreeMap;

/**
 * What the abstract crafting cannot know by itself (R1.33, R1.34), told by whoever sees the world:
 * the level of each village's best worker per job, how many of its craftsmen worked at its
 * workshops today, and what each village keeps back for its own needs (buildings under way, a guard to hire). Not saved: it is observed again every few seconds.
 */
public final class CraftingContext {

    /** A village whose workers were never seen counts them as level 1. */
    public static final int UNSEEN_LEVEL = 1;

    private record Key(VillageId village, ResourceId what) implements Comparable<Key> {

        @Override
        public int compareTo(Key other) {
            int byVillage = village.compareTo(other.village);
            return byVillage != 0 ? byVillage : what.compareTo(other.what);
        }
    }

    private final TreeMap<Key, Integer> levels = new TreeMap<>();
    private final TreeMap<Key, Long> reserves = new TreeMap<>();
    private final TreeMap<Key, Integer> craftsmen = new TreeMap<>();

    public int level(VillageId village, ResourceId job) {
        return levels.getOrDefault(new Key(village, job), UNSEEN_LEVEL);
    }

    public void observeLevel(VillageId village, ResourceId job, int level) {
        levels.put(new Key(village, job), level);
    }

    /**
     * How many of the village's craftsmen of {@code job} worked at one of its workshops today (each
     * at a workstation of its own); none for a village whose workshops were never seen.
     */
    public int craftsmen(VillageId village, ResourceId job) {
        return craftsmen.getOrDefault(new Key(village, job), 0);
    }

    public void observeCraftsmen(VillageId village, ResourceId job, int count) {
        if (count > 0) {
            craftsmen.put(new Key(village, job), count);
        } else {
            craftsmen.remove(new Key(village, job));
        }
    }

    /** Units of {@code good} the village keeps back for its own needs. */
    public long reserved(VillageId village, ResourceId good) {
        return reserves.getOrDefault(new Key(village, good), 0L);
    }

    public void reserve(VillageId village, ResourceId good, long amount) {
        if (amount > 0) {
            reserves.put(new Key(village, good), amount);
        } else {
            reserves.remove(new Key(village, good));
        }
    }

    /** Forgets everything about a village that is gone. */
    public void forget(VillageId village) {
        levels.keySet().removeIf(key -> key.village().equals(village));
        reserves.keySet().removeIf(key -> key.village().equals(village));
        craftsmen.keySet().removeIf(key -> key.village().equals(village));
    }
}
