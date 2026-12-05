package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * When villages decide what to build: a village first seen (freshly found, or loaded with the
 * world) settles in for {@link #SETTLE_TICKS} and then holds its first council the same day, so a
 * player arriving sees it get to work; after that, at most once per game day. Villages due at the
 * same time meet one per check, so their decisions (lot planning reads the terrain) are spread
 * over several checks instead of piling up in one server tick.
 */
public final class GrowthCouncil {

    /** Half a minute between a village being seen and its first council. */
    public static final long SETTLE_TICKS = 600;

    /** The game tick from which each village may meet next. */
    private final Map<VillageId, Long> nextMeeting = new LinkedHashMap<>();

    /** The first of {@code villages} whose council is due, which meets now; the others wait for a later check. */
    public Optional<VillageId> nextToMeet(Collection<VillageId> villages, long gameTime) {
        villages.forEach(village -> nextMeeting.putIfAbsent(village, gameTime + SETTLE_TICKS));
        return villages.stream().filter(village -> meets(village, gameTime)).findFirst();
    }

    /** Whether the village decides now; if so, its next decision is due the following day. */
    public boolean meets(VillageId village, long gameTime) {
        long due = nextMeeting.computeIfAbsent(village, unused -> gameTime + SETTLE_TICKS);
        if (gameTime < due) {
            return false;
        }
        nextMeeting.put(village, (GameTime.day(gameTime) + 1) * GameTime.TICKS_PER_DAY);
        return true;
    }
}
