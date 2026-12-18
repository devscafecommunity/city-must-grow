package com.devscafe.citymustgrow.core.defense.troop;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment.Price;
import java.util.List;
import java.util.Objects;

/**
 * One troop of a culture's tree ({@code data/<ns>/citymustgrow/troop/<culture>/<name>.json}): for the
 * rest of the mod it is a persona (its id is the persona's and the census office's); here only what
 * the tree needs.
 *
 * @param id         {@code citymustgrow:troop/desert/spearman}
 * @param culture    the culture's id ({@code citymustgrow:desert})
 * @param tier       1 (recruit) to {@link #MAX_TIER}
 * @param line       its line in the tree
 * @param ranged     whether it fights with a bow or crossbow (else hand to hand)
 * @param upgradesTo what it may become next, one tier up; empty at the top of its line
 * @param xp         the experience it needs before it is upgraded (0 at the top of its line)
 * @param cost       what the village pays from its stock to make a soldier into this troop (its kit)
 */
public record Troop(ResourceId id, ResourceId culture, int tier, TroopLine line, boolean ranged,
                    List<ResourceId> upgradesTo, long xp, List<Price> cost) {

    public static final int MAX_TIER = 6;

    public Troop {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(culture, "culture");
        Objects.requireNonNull(line, "line");
        upgradesTo = List.copyOf(upgradesTo);
        cost = List.copyOf(cost);
        if (tier < 1 || tier > MAX_TIER) {
            throw new IllegalArgumentException("a troop's tier is 1.." + MAX_TIER + ": " + id + " " + tier);
        }
        if (xp < 0) {
            throw new IllegalArgumentException("negative experience: " + id);
        }
    }

    /** Whether it is at the top of its line: no upgrade. */
    public boolean top() {
        return upgradesTo.isEmpty();
    }
}
