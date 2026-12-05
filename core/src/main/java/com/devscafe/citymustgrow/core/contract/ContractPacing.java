package com.devscafe.citymustgrow.core.contract;

/**
 * How fast a contract trades (R1.18): in batches at a fixed interval, never because a funnel
 * delivered something, so the pace is the contract's whatever the funnels do. A batch is one trade of
 * at most {@code lot} units; a contract makes at most {@code dailyTrades} a game day. The default is
 * 24 trades a day (one an hour of game time), like a villager restocked twice.
 */
public record ContractPacing(int intervalTicks, int dailyTrades, int lot) {

    public static final ContractPacing DEFAULT = new ContractPacing(1_000, 24, 8);

    public ContractPacing {
        if (intervalTicks < 1 || dailyTrades < 1 || lot < 1) {
            throw new IllegalArgumentException("pacing values must be positive: " + intervalTicks + ", " + dailyTrades + ", " + lot);
        }
    }

    /** Whether a contract with this phase (spreads contracts over the interval) trades on this tick. */
    public boolean due(long gameTime, int phase) {
        return Math.floorMod(gameTime + phase, intervalTicks) == 0;
    }
}
