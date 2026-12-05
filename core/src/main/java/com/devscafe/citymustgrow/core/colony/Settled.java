package com.devscafe.citymustgrow.core.colony;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.OptionalLong;

/**
 * A colony founded as data (R2.31) that has not been built yet: it waits for loaded chunks, then
 * is given a bell and a place. If its land turns out unfit ({@code failingSince}), its people go
 * home after a while (R2.32).
 */
public record Settled(VillageId village, VillageId origin, OptionalLong failingSince) {

    public Settled failing(long day) {
        return failingSince.isPresent() ? this : new Settled(village, origin, OptionalLong.of(day));
    }

    public Settled recovered() {
        return new Settled(village, origin, OptionalLong.empty());
    }
}
