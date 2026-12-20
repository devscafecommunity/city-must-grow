package com.devscafe.citymustgrow.core.tavern;

import java.util.ArrayList;
import java.util.List;

/**
 * Pay day (decision tavernas-e-mercenarios §6): every day of the world each follower is owed their
 * wage. The player's purse pays those who joined first first, for every day owed; whoever is left
 * unpaid leaves (a mercenary's loyalty is his pay, as in Mount &amp; Blade). Days the player was
 * away count at most {@link #MOST_DAYS_OWED}: a retinue is not ruined by a night offline.
 */
public final class Payroll {

    /** The most days of wages one pay day asks. */
    public static final int MOST_DAYS_OWED = 2;

    private Payroll() {
    }

    /**
     * What pay day on {@code today} does to {@code retinue} with {@code purse} emeralds to pay from.
     *
     * @param retinue the retinue as it stands
     * @param paid    emeralds taken from the purse
     * @param left    who left unpaid, in the order they had joined
     */
    public record Settlement(Retinue retinue, long paid, List<Retinue.Member> left) {

        public Settlement {
            left = List.copyOf(left);
        }
    }

    /** How many days of wages are owed on {@code today}. */
    public static long daysOwed(Retinue retinue, long today) {
        if (retinue.members().isEmpty() || today <= retinue.paidUntil()) {
            return 0;
        }
        return Math.min(MOST_DAYS_OWED, today - retinue.paidUntil());
    }

    public static Settlement settle(Retinue retinue, long today, long purse) {
        return settle(retinue, today, purse, Retinue.Member::wage);
    }

    /**
     * The same, each member asked {@code wage} of them a day rather than their wage as hired (the
     * caravan master pays the stashed half: decision mestre-da-caravana §3).
     */
    public static Settlement settle(Retinue retinue, long today, long purse, java.util.function.ToIntFunction<Retinue.Member> wage) {
        long days = daysOwed(retinue, today);
        if (days == 0) {
            return new Settlement(retinue, 0, List.of());
        }
        long left = purse;
        var kept = new ArrayList<Retinue.Member>();
        var gone = new ArrayList<Retinue.Member>();
        for (var member : retinue.members()) {
            long owed = (long) wage.applyAsInt(member) * days;
            if (owed <= left) {
                left -= owed;
                kept.add(member);
            } else {
                gone.add(member);
            }
        }
        return new Settlement(new Retinue(kept, today, retinue.nextNumber()), purse - left, gone);
    }
}
