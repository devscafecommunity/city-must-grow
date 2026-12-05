package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.List;

/**
 * Use case: two villages that turned out to be one settlement (their centers ended up within
 * a few blocks (see {@link #DEFAULT_DISTANCE}, configurable), sharing the same beds, workstations and bell) become one (R0.3).
 * The village with the lowest id survives. What the other held moves over exactly once: its
 * warehouse chest stays in the world and stops being the village's (what it showed leaves the
 * stock first, so nothing is counted twice), the rest of its stock, its people and its log go to
 * the survivor, and its buildings plan is dropped (the buildings stand; the survivor's scan sees them).
 */
public final class VillageMerger {

    /** Centers closer than this many blocks are one settlement, by default. */
    public static final int DEFAULT_DISTANCE = 12;
    public static final String MERGED = "merged";

    private final VillageRepository repository;
    private final int distance;

    /** @param distance centers closer than this (blocks) are merged; 0 never merges */
    public VillageMerger(VillageRepository repository, int distance) {
        this.repository = repository;
        this.distance = distance;
    }

    /** Merges every pair of near villages; returns the villages that were absorbed. */
    public List<Village> mergeNeighbours(long day) {
        var absorbed = new ArrayList<Village>();
        long limit = (long) distance * distance;
        boolean merged = true;
        while (merged) {
            merged = false;
            var villages = repository.all();
            search:
            for (int i = 0; i < villages.size(); i++) {
                for (int j = i + 1; j < villages.size(); j++) {
                    var first = villages.get(i);
                    var second = villages.get(j);
                    var apart = first.site().center().horizontalDistanceSquared(second.site().center());
                    // Equal centers are villages founded on purpose at one spot (by command): left alone. So are villages with
                    // nobody in them: they are on their way out (R0.3), not one settlement with a living one.
                    if (apart > 0 && apart < limit && first.population() > 0 && second.population() > 0) {
                        merge(first, second, day);
                        absorbed.add(second);
                        merged = true;
                        break search;
                    }
                }
            }
        }
        return absorbed;
    }

    /** {@code absorbed} becomes part of {@code survivor}. */
    public void merge(Village survivor, Village absorbed, long day) {
        absorbed.loseStorehouse();
        absorbed.stockpile().snapshot().forEach((item, amount) -> {
            long moved = absorbed.stockpile().withdrawUpTo(item, amount);
            survivor.stockpile().deposit(item, moved);
        });
        int joining = absorbed.population();
        survivor.growPopulation(joining);
        absorbed.shrinkPopulation(joining);
        survivor.life().chronicle().record(day, MERGED, joining);
        repository.save(survivor);
        repository.remove(absorbed.id());
    }
}
