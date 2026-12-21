package com.devscafe.citymustgrow.core.weapon;

/**
 * How hot a piece of metal is (decision forja-e-armas, section 4). A stack only carries the game
 * time at which it is cold again; out of the fire it loses {@link #COOLING} degrees a tick, so its
 * temperature at any moment is a plain function of that time, and a burning forge pushes the time
 * forward by {@link #HEATING} degrees a tick.
 */
public final class Heat {

    /** The hottest a forge makes metal. */
    public static final int MAX = 1200;
    /** Degrees lost each tick out of the fire. */
    public static final int COOLING = 1;
    /** Degrees gained each tick on a burning forge. */
    public static final int HEATING = 5;
    public static final int WARM_FROM = 300;
    public static final int RED_FROM = 650;
    public static final int WHITE_FROM = 1000;

    /** The bands a smith reads from the metal's colour. */
    public enum Band {
        /** Cannot be worked: a blow flaws it. */
        COLD,
        /** Cooling: too cold to work or to harden. */
        WARM,
        /** Red-hot: works under the hammer, and the right moment to quench. */
        RED,
        /** White-hot: works, but quenching it now cracks it. */
        WHITE;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** Whether a blow shapes the metal. */
        public boolean workable() {
            return this == RED || this == WHITE;
        }
    }

    private Heat() {
    }

    /** The temperature at {@code now} of metal that is cold at {@code coldAt}. */
    public static int temperature(long coldAt, long now) {
        return (int) Math.max(0, Math.min(MAX, (coldAt - now) * COOLING));
    }

    /** When metal at {@code temperature} at {@code now} is cold again. */
    public static long coldAt(int temperature, long now) {
        return now + Math.max(0, Math.min(MAX, temperature)) / COOLING;
    }

    /** One tick on a burning forge: the new time at which it is cold. */
    public static long heated(long coldAt, long now) {
        return coldAt(temperature(coldAt, now) + HEATING + COOLING, now);
    }

    public static Band band(int temperature) {
        if (temperature >= WHITE_FROM) {
            return Band.WHITE;
        }
        if (temperature >= RED_FROM) {
            return Band.RED;
        }
        return temperature >= WARM_FROM ? Band.WARM : Band.COLD;
    }

    public static Band band(long coldAt, long now) {
        return band(temperature(coldAt, now));
    }
}
