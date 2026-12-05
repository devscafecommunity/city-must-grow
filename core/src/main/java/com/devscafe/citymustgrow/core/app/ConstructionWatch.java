package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Notices works that have stopped (R2.5): no builder is getting anywhere (dead, gone, no materials
 * to carry, unreachable lot). Each check compares the steps done with the last time; a work that
 * has not moved for {@code stalledTicks} is abandoned. Progress itself is saved with the village,
 * so a restart resumes where it was; this watch only forgets (a restart gives a work a fresh clock).
 */
public final class ConstructionWatch {

    private record Mark(int stepsDone, long since) {
    }

    private final long stalledTicks;
    private final Map<VillageId, Mark> marks = new LinkedHashMap<>();

    public ConstructionWatch(long stalledTicks) {
        if (stalledTicks < 1) {
            throw new IllegalArgumentException("stalled time must be positive: " + stalledTicks);
        }
        this.stalledTicks = stalledTicks;
    }

    /** True when the village's work has made no progress for the stalled time (check it again to keep watching). */
    public boolean abandoned(Village village, long now) {
        var construction = village.construction();
        if (construction.isEmpty()) {
            marks.remove(village.id());
            return false;
        }
        int done = construction.get().stepsDone();
        var mark = marks.get(village.id());
        if (mark == null || mark.stepsDone() != done) {
            marks.put(village.id(), new Mark(done, now));
            return false;
        }
        return now - mark.since() >= stalledTicks;
    }

    public void forget(Village village) {
        marks.remove(village.id());
    }
}
