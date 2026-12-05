package com.devscafe.citymustgrow.core.colony;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Objects;
import java.util.Optional;

/**
 * Where a village comes from (R2.17): the root village of its line, its generation (the root is
 * generation 0, "A"; its colonies are "B", theirs "C"...) and the village that sent it out.
 * Natural and vanilla villages have none.
 */
public record Lineage(VillageId root, int generation, Optional<VillageId> parent) {

    public Lineage {
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(parent, "parent");
        if (generation < 0 || (generation == 0) == parent.isPresent()) {
            throw new IllegalArgumentException("only a root has generation 0 and no parent: " + generation);
        }
    }

    public static Lineage rootedAt(VillageId village) {
        return new Lineage(village, 0, Optional.empty());
    }

    /** The lineage of a colony founded by {@code parent}, a village of this line. */
    public Lineage colonyOf(VillageId parentVillage) {
        return new Lineage(root, generation + 1, Optional.of(parentVillage));
    }

    /** "A", "B"... "Z", then "AA", "AB"... */
    public String letter() {
        var letters = new StringBuilder();
        int rest = generation;
        do {
            letters.insert(0, (char) ('A' + rest % 26));
            rest = rest / 26 - 1;
        } while (rest >= 0);
        return letters.toString();
    }
}
