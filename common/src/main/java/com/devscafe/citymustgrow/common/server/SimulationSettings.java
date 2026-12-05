package com.devscafe.citymustgrow.common.server;

/**
 * Engine tunables (not gameplay content, which comes from data packs). Hard-coded defaults
 * for now; they move to a server config file later.
 */
public record SimulationSettings(long tickBudgetNanos, int detectionPeriodTicks, int maxCatchUpDays,
                                 int nutritionPerVillager, int workStepTicks, int storehouseSyncTicks) {

    private static final long DEFAULT_TICK_BUDGET_NANOS = 2_000_000L;
    private static final int DEFAULT_MAX_CATCH_UP_DAYS = 60;
    /** Village detection around players runs every second per dimension (a found village gets going at once). */
    private static final int DEFAULT_DETECTION_PERIOD_TICKS = 20;
    /** Daily food need per villager, in vanilla villager food points (one bread = 4). */
    private static final int DEFAULT_NUTRITION_PER_VILLAGER = 2;
    /** Physical workers act every half second (one log per step while chopping). */
    private static final int DEFAULT_WORK_STEP_TICKS = 10;
    /** Warehouse chests are reconciled with the stock every second. */
    private static final int DEFAULT_STOREHOUSE_SYNC_TICKS = 20;

    public static SimulationSettings defaults() {
        return new SimulationSettings(DEFAULT_TICK_BUDGET_NANOS, DEFAULT_DETECTION_PERIOD_TICKS,
                DEFAULT_MAX_CATCH_UP_DAYS, DEFAULT_NUTRITION_PER_VILLAGER, DEFAULT_WORK_STEP_TICKS,
                DEFAULT_STOREHOUSE_SYNC_TICKS);
    }
}
