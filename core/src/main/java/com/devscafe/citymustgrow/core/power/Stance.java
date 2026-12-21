package com.devscafe.citymustgrow.core.power;

/**
 * What an attacker does, from its disadvantage against its target and the temptation of what the
 * target carries (decision bandidos-e-desvantagem §2.5). No luck in it: chance only decides whether
 * they meet at all.
 */
public enum Stance {
    /** Far the stronger: they call for the purse first, then attack. */
    DEMAND,
    /** Strong enough, or tempted enough: they attack. */
    ATTACK,
    /** Too weak for what is on offer: they flee. */
    FLEE;

    /** Twice the target's strength or more: they demand before they strike. */
    public static final double DEMANDING = -1;
    /** Once fighting, they break only this far past what they would have braved. */
    public static final double NERVE = 0.5;

    /** The stance of attackers at {@code disadvantage} against a target tempting them by {@code temptation}. */
    public static Stance of(double disadvantage, double temptation) {
        if (disadvantage <= DEMANDING) {
            return DEMAND;
        }
        return disadvantage <= temptation ? ATTACK : FLEE;
    }

    /** Whether attackers already fighting hold on, or break and flee. */
    public static boolean holds(double disadvantage, double temptation) {
        return disadvantage <= temptation + NERVE;
    }
}
