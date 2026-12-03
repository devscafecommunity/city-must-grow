package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;

/**
 * Advances a village's abstract simulation to a given game time, one whole day at a time.
 *
 * <p>Online ticking and offline catch-up are the same operation: catching up 20 days in one
 * call yields exactly the same state as 20 daily calls. Partial days carry over. To keep a
 * returning player from triggering a lag spike, at most {@code maxCatchUpDays} are simulated
 * per call and the excess is skipped.
 */
public final class VillageSimulator {

    public static final long TICKS_PER_DAY = GameTime.TICKS_PER_DAY;

    private final List<SimulationSystem> systems;
    private final int maxCatchUpDays;

    public VillageSimulator(List<SimulationSystem> systems, int maxCatchUpDays) {
        this.systems = List.copyOf(systems);
        this.maxCatchUpDays = maxCatchUpDays;
    }

    /** Returns the number of days actually simulated. */
    public int advanceTo(Village village, long gameTime) {
        long pendingDays = Math.max(0, (gameTime - village.simulatedUntil()) / TICKS_PER_DAY);
        long skippedDays = Math.max(0, pendingDays - maxCatchUpDays);
        village.markSimulatedUntil(village.simulatedUntil() + skippedDays * TICKS_PER_DAY);

        int simulated = (int) (pendingDays - skippedDays);
        for (int i = 0; i < simulated; i++) {
            simulateOneDay(village);
        }
        return simulated;
    }

    private void simulateOneDay(Village village) {
        var context = new DayContext(village.simulatedUntil() / TICKS_PER_DAY, village.random());
        systems.forEach(system -> system.simulateDay(village, context));
        village.markSimulatedUntil(village.simulatedUntil() + TICKS_PER_DAY);
    }
}
