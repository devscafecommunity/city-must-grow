package com.devscafe.citymustgrow.core.village;

/**
 * Where a village is in its life (R0.3). A village with people is {@link #ACTIVE}; with nobody left
 * it goes {@link #DORMANT}, then {@link #ABANDONED} and, after the configured deadline, is
 * {@link #DISSOLVED} (removed). People coming back at any point before that make it active again.
 */
public enum Lifecycle {
    ACTIVE,
    /** Empty, but not for long: still kept as it is. */
    DORMANT,
    /** Empty for a good while: its buildings stand, nobody works there. */
    ABANDONED,
    /** Empty past the deadline: gone from the books. */
    DISSOLVED;

    /** Days empty before a village counts as abandoned, and before it is dissolved. */
    public record Deadlines(int abandonAfterDays, int dissolveAfterDays) {

        /** A week empty is abandoned, a month empty is dissolved. */
        public static final Deadlines DEFAULT = new Deadlines(7, 30);
        /** Villages are never dissolved. */
        public static final Deadlines NEVER = new Deadlines(Integer.MAX_VALUE, Integer.MAX_VALUE);

        public Deadlines {
            if (abandonAfterDays < 1 || dissolveAfterDays < abandonAfterDays) {
                throw new IllegalArgumentException("need 1 <= abandonAfterDays <= dissolveAfterDays: "
                        + abandonAfterDays + ", " + dissolveAfterDays);
            }
        }

        public Lifecycle of(int emptyDays) {
            if (emptyDays <= 0) {
                return ACTIVE;
            }
            if (emptyDays >= dissolveAfterDays) {
                return DISSOLVED;
            }
            return emptyDays >= abandonAfterDays ? ABANDONED : DORMANT;
        }
    }
}
