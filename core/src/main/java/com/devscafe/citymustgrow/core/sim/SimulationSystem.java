package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.village.Village;

/**
 * One responsibility of the abstract daily simulation (production, consumption, growth...).
 *
 * <p>Implementations must be deterministic: all randomness comes from {@link DayContext#random()}
 * and they never touch the world. The same code runs for loaded and unloaded villages.
 */
@FunctionalInterface
public interface SimulationSystem {

    void simulateDay(Village village, DayContext context);
}
