package com.devscafe.citymustgrow.core.party;

/**
 * What one of the retinue was told by the caravan master (decision mestre-da-caravana §2): follow
 * the player, hold their ground where they stand, or be stashed in the caravan, out of the world
 * (no body, kept in the party's roll, at half wage).
 */
public enum Stance {
    /** Walks after the player, as the retinue always did. */
    FOLLOW(true, true, 100),
    /** Stays where they stood when told; fights what comes. */
    WAIT(true, false, 100),
    /** Out of the world, in the caravan: no body, half wage, no experience. */
    STASHED(false, false, 50);

    private static final int PERCENT = 100;

    private final boolean bodied;
    private final boolean walks;
    private final int wagePercent;

    Stance(boolean bodied, boolean walks, int wagePercent) {
        this.bodied = bodied;
        this.walks = walks;
        this.wagePercent = wagePercent;
    }

    /** Whether they have a body in the world. */
    public boolean bodied() {
        return bodied;
    }

    /** Whether their body walks after the player. */
    public boolean walks() {
        return walks;
    }

    /** What a member of daily {@code wage} is paid at this stance: rounded up, never free if the wage is not. */
    public int wage(int wage) {
        return (wage * wagePercent + PERCENT - 1) / PERCENT;
    }
}
