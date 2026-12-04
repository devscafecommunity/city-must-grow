package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.core.village.VillageId;

/**
 * What defense needs from the village network (Phase 5): how fond two villages are of each other,
 * from what fondness on they lend each other guards, and telling it when one did.
 */
public interface Allies {

    /** No network: every neighbour helps, nobody remembers it. */
    Allies NONE = new Allies() {
        @Override
        public int affinity(VillageId one, VillageId other) {
            return 0;
        }

        @Override
        public int mutualDefenseAffinity() {
            return 0;
        }

        @Override
        public void helped(VillageId lender, VillageId helped) {
        }
    };

    int affinity(VillageId one, VillageId other);

    int mutualDefenseAffinity();

    /** {@code lender} sent a guard to {@code helped}: friendship grows. */
    void helped(VillageId lender, VillageId helped);
}
