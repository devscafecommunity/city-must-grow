package com.devscafe.citymustgrow.core.governance;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A royal village as its king rules it: who is king and since when, the people's contentment and
 * how they take it, the tax and the decree in force, the emeralds owed to the king (taxes he has
 * not collected yet), and the counters the ills of a bad reign wait on.
 *
 * @param village      the royal village
 * @param king         the king (a player), king for good
 * @param kingName     the king's name when crowned
 * @param crownedDay   the day the realm was founded
 * @param contentment  the people's contentment, 0 to 100
 * @param stage        how they took the last day ({@link Unrest#of} the contentment, or calm in the first days)
 * @param tax          the tax in force
 * @param decree       the decree last made, if any
 * @param decreeUntil  the last day it holds
 * @param purse        emeralds taxed and not yet collected by the king
 * @param lastDay      the last day the village took
 * @param lowDays      days in a row below the rioting floor
 * @param lastRiotDay  the day of the last riot ({@code Long.MIN_VALUE / 2} for none)
 * @param unpaidDays   days in a row the soldiers went unpaid
 * @param garrison     the most guards the king keeps in it; {@link #FREE}: the village decides
 */
public record Reign(VillageId village, UUID king, String kingName, long crownedDay, int contentment, Unrest stage, Tax tax,
                    Optional<Decree> decree, long decreeUntil, long purse, long lastDay, int lowDays, long lastRiotDay,
                    int unpaidDays, int garrison) {

    /** No riot yet. */
    public static final long NEVER = Long.MIN_VALUE / 2;
    /** The king leaves the size of the garrison to the village. */
    public static final int FREE = Integer.MAX_VALUE;

    public Reign {
        Objects.requireNonNull(village, "village");
        Objects.requireNonNull(king, "king");
        Objects.requireNonNull(kingName, "kingName");
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(tax, "tax");
        Objects.requireNonNull(decree, "decree");
        contentment = Math.max(0, Math.min(100, contentment));
        purse = Math.max(0, purse);
        garrison = Math.max(0, garrison);
    }

    /** The realm {@code king} founds at {@code village} on {@code day}. */
    public static Reign crowned(VillageId village, UUID king, String kingName, long day, GovernanceSettings settings) {
        return new Reign(village, king, kingName, day, settings.startContentment(), Unrest.of(settings.startContentment()),
                Tax.NONE, Optional.empty(), day, 0, day, 0, NEVER, 0, FREE);
    }

    /** The decree in force on {@code day}, if any. */
    public Optional<Decree> decreeOn(long day) {
        return decree.filter(made -> day <= decreeUntil);
    }

    /** Whether {@code day} is one of the realm's first, spared days. */
    public boolean young(long day, GovernanceSettings settings) {
        return day < crownedDay + settings.graceDays();
    }

    public Ruler ruler() {
        return Ruler.king(king, kingName, crownedDay);
    }

    public Reign withTax(Tax next) {
        return new Reign(village, king, kingName, crownedDay, contentment, stage, next, decree, decreeUntil, purse, lastDay,
                lowDays, lastRiotDay, unpaidDays, garrison);
    }

    /** {@code made} holds from tomorrow for its days. */
    public Reign withDecree(Decree made, long day) {
        return new Reign(village, king, kingName, crownedDay, contentment, stage, tax, Optional.of(made), day + made.days(),
                purse, lastDay, lowDays, lastRiotDay, unpaidDays, garrison);
    }

    /** The king keeps at most {@code most} guards in the village ({@link #FREE}: the village decides). */
    public Reign withGarrison(int most) {
        return new Reign(village, king, kingName, crownedDay, contentment, stage, tax, decree, decreeUntil, purse, lastDay,
                lowDays, lastRiotDay, unpaidDays, most);
    }

    /** The purse emptied: the king took what it held. */
    public Reign collected() {
        return new Reign(village, king, kingName, crownedDay, contentment, stage, tax, decree, decreeUntil, 0, lastDay,
                lowDays, lastRiotDay, unpaidDays, garrison);
    }

    /** The same reign with a contentment set by hand (debug, tests). */
    public Reign withContentment(int value) {
        return new Reign(village, king, kingName, crownedDay, value, Unrest.of(value), tax, decree, decreeUntil, purse, lastDay,
                lowDays, lastRiotDay, unpaidDays, garrison);
    }

    Reign took(long day, int newContentment, Unrest newStage, long newPurse, int newLowDays, long newLastRiotDay,
               int newUnpaidDays) {
        return new Reign(village, king, kingName, crownedDay, newContentment, newStage, tax, decree, decreeUntil, newPurse, day,
                newLowDays, newLastRiotDay, newUnpaidDays, garrison);
    }
}
