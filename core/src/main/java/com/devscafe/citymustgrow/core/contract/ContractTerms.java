package com.devscafe.citymustgrow.core.contract;

/**
 * What a contract has earned and paid, kept with its id in the {@link ContractBook} so it outlives
 * its block (R1.23, R1.24): its XP, the day its lease runs to, and since when it is suspended (broken
 * or blown up, its item not placed again yet), or {@link #ACTIVE}.
 */
public record ContractTerms(long xp, long paidUntilDay, long suspendedSinceDay) {

    public static final long ACTIVE = -1;

    public ContractTerms {
        if (xp < 0) {
            throw new IllegalArgumentException("xp must not be negative: " + xp);
        }
        if (suspendedSinceDay < ACTIVE) {
            throw new IllegalArgumentException("suspendedSinceDay must be a day or ACTIVE: " + suspendedSinceDay);
        }
    }

    /** A new contract: no XP, its first lease already paid (it was bought with an emerald). */
    public static ContractTerms fresh(long day) {
        return new ContractTerms(0, day + ContractLease.DAYS, ACTIVE);
    }

    public boolean suspended() {
        return suspendedSinceDay != ACTIVE;
    }

    public int level() {
        return ContractLevel.of(xp);
    }

    public ContractTerms withXp(long replacement) {
        return new ContractTerms(replacement, paidUntilDay, suspendedSinceDay);
    }

    public ContractTerms paidUntil(long day) {
        return new ContractTerms(xp, day, suspendedSinceDay);
    }

    public ContractTerms suspendedOn(long day) {
        return new ContractTerms(xp, paidUntilDay, Math.max(0, day));
    }

    public ContractTerms resumed() {
        return new ContractTerms(xp, paidUntilDay, ACTIVE);
    }
}
