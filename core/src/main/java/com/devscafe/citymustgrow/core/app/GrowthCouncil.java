package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * When villages decide what to build: at most once per game day each, and never on the day a
 * village is first seen (a freshly found or loaded village settles in before starting works).
 * Villages due at the same time meet one per check, so their decisions (lot planning reads the
 * terrain) are spread over several checks instead of piling up in one server tick.
 */
public final class GrowthCouncil {

    private final Map<VillageId, Long> nextMeeting = new HashMap<>();

    /** The first of {@code villages} whose council is due, which meets now; the others wait for a later check. */
    public Optional<VillageId> nextToMeet(Collection<VillageId> villages, long gameTime) {
        long tomorrow = GameTime.day(gameTime) + 1;
        villages.forEach(village -> nextMeeting.putIfAbsent(village, tomorrow));
        return villages.stream().filter(village -> meets(village, gameTime)).findFirst();
    }

    /** Whether the village decides now; if so, its next decision is due the following day. */
    public boolean meets(VillageId village, long gameTime) {
        long today = GameTime.day(gameTime);
        long due = nextMeeting.computeIfAbsent(village, unused -> today + 1);
        if (today < due) {
            return false;
        }
        nextMeeting.put(village, today + 1);
        return true;
    }
}
