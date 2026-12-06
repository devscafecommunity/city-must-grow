package com.devscafe.citymustgrow.core.contract;

/**
 * The lease of a contract (R1.24): a week of game days at a time, paid in emeralds that leave the
 * world (a sink, next to the treasury's own of R4.7). The rent grows with the level the contract works
 * at. A contract whose lease ran out pauses until it finds the rent in its own slots; the new week
 * starts on the day it pays, so a paused contract owes nothing for the days it did not work.
 */
public final class ContractLease {

    /** Game days a lease runs. */
    public static final int DAYS = 7;

    private ContractLease() {
    }

    /** Emeralds a week costs at {@code level}: 4 at level 1, 12 at level 5. */
    public static long rent(int level) {
        return 2 + 2L * Math.max(ContractLevel.MIN, Math.min(ContractLevel.MAX, level));
    }

    /** Whether the lease of {@code terms} has run out on {@code day}. */
    public static boolean due(ContractTerms terms, long day) {
        return day >= terms.paidUntilDay();
    }

    /** The terms after paying the rent on {@code day}: a week from that day. */
    public static ContractTerms renewed(ContractTerms terms, long day) {
        return terms.paidUntil(Math.max(terms.paidUntilDay(), day) + DAYS);
    }

    /** Whole days left on the lease, never negative. */
    public static long daysLeft(ContractTerms terms, long day) {
        return Math.max(0, terms.paidUntilDay() - day);
    }
}
