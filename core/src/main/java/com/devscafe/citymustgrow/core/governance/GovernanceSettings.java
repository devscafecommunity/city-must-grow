package com.devscafe.citymustgrow.core.governance;

/**
 * The {@code governance} section of the server config (decision direito-de-reinar §6).
 *
 * @param enabled           off: no Right to Rule is honoured and no royal village takes its day
 * @param graceDays         a realm's first days are spared: no ill fires and contentment stays calm
 * @param foundingDistance  a realm is founded at least this far from any village's center
 * @param realmsPerPlayer   the most villages a player may be king of
 * @param startContentment  the contentment a village is crowned with
 * @param famineAfterDays   hungry days in a row after which a famine kills
 * @param riotPermille      a rioting village's chance of a riot each day, in thousandths
 * @param riotCooldownDays  the least days between two riots
 * @param riotLossPercent   what a riot takes of the emeralds and of the village's most plentiful good
 * @param revoltDays        days in a row below the rioting floor after which the village revolts
 * @param desertAfterDays   days in a row the soldiers go unpaid after which one deserts
 * @param wagePerMille      thousandths of an emerald a soldier is paid a day
 */
public record GovernanceSettings(boolean enabled, int graceDays, int foundingDistance, int realmsPerPlayer,
                                 int startContentment, int famineAfterDays, int riotPermille, int riotCooldownDays,
                                 int riotLossPercent, int revoltDays, int desertAfterDays, int wagePerMille) {

    public static final GovernanceSettings DEFAULT = new GovernanceSettings(true, 5, 160, 1, 60, 3, 350, 2, 20, 3, 3, 200);

    public GovernanceSettings {
        if (graceDays < 0 || foundingDistance < 0 || realmsPerPlayer < 0 || startContentment < 0 || startContentment > 100
                || famineAfterDays < 1 || riotPermille < 0 || riotPermille > 1000 || riotCooldownDays < 0
                || riotLossPercent < 0 || riotLossPercent > 100 || revoltDays < 1 || desertAfterDays < 1 || wagePerMille < 0) {
            throw new IllegalArgumentException("governance settings out of range: " + graceDays + ", " + foundingDistance + ", "
                    + realmsPerPlayer + ", " + startContentment + ", " + famineAfterDays + ", " + riotPermille + ", "
                    + riotCooldownDays + ", " + riotLossPercent + ", " + revoltDays + ", " + desertAfterDays + ", " + wagePerMille);
        }
    }

    /** Emeralds {@code soldiers} are paid on {@code day}, fractions carried over whole days. */
    public long wages(int soldiers, long day) {
        long rate = (long) wagePerMille * Math.max(0, soldiers);
        return Math.floorDiv(rate * (day + 1), 1000) - Math.floorDiv(rate * day, 1000);
    }
}
