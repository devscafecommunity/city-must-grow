package com.devscafe.citymustgrow.core.commerce;

import java.util.Locale;

/**
 * How good a horse the dealer has to sell (decision comercios §2), from the cheap nag to the
 * knight's destrier: each grade's numbers fall within its own bounds (vanilla's horses span 0.1125 to
 * 0.3375 speed, 0.4 to 1.0 jump, 15 to 30 health), at a base price. The better grades are only shown
 * to a rider who knows what to look for ({@link #ridingNeeded}).
 */
public enum HorseGrade {
    /** An old work horse: cheap, slow, honest. */
    NAG(new Bounds(0.14, 0.19), new Bounds(0.45, 0.6), new Bounds(15, 19), 8, 0, 4),
    /** A riding horse for the road. */
    HACKNEY(new Bounds(0.19, 0.25), new Bounds(0.55, 0.75), new Bounds(18, 24), 16, 0, 4),
    /** A swift horse, the messenger's and the hunter's. */
    COURSER(new Bounds(0.25, 0.31), new Bounds(0.7, 0.95), new Bounds(20, 26), 32, 3, 2),
    /** A knight's warhorse: strong and fast, at a lord's price. */
    DESTRIER(new Bounds(0.27, 0.33), new Bounds(0.6, 0.85), new Bounds(26, 30), 56, 6, 1);

    /** A number's bounds, low to high. */
    public record Bounds(double low, double high) {

        public Bounds {
            if (!(low <= high)) {
                throw new IllegalArgumentException("low above high: " + low + " > " + high);
            }
        }

        /** The value {@code fraction} of the way from low to high. */
        public double at(double fraction) {
            return low + (high - low) * Math.clamp(fraction, 0, 1);
        }

        /** How far {@code value} lies from low to high, from 0 to 1. */
        public double fraction(double value) {
            return high == low ? 1 : Math.clamp((value - low) / (high - low), 0, 1);
        }

        public boolean holds(double value) {
            return value >= low && value <= high;
        }
    }

    private final Bounds speed;
    private final Bounds jump;
    private final Bounds health;
    private final int basePrice;
    private final int ridingNeeded;
    private final int weight;

    HorseGrade(Bounds speed, Bounds jump, Bounds health, int basePrice, int ridingNeeded, int weight) {
        this.speed = speed;
        this.jump = jump;
        this.health = health;
        this.basePrice = basePrice;
        this.ridingNeeded = ridingNeeded;
        this.weight = weight;
    }

    public Bounds speed() {
        return speed;
    }

    public Bounds jump() {
        return jump;
    }

    public Bounds health() {
        return health;
    }

    /** Emeralds a horse of the grade's middling numbers is worth. */
    public int basePrice() {
        return basePrice;
    }

    /** The Riding level a buyer needs before the dealer shows this grade. */
    public int ridingNeeded() {
        return ridingNeeded;
    }

    /** How often the dealer has one, against the other grades shown. */
    public int weight() {
        return weight;
    }

    /** Its name in lang keys and saves. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The grade of this name ({@link #key()}), or the nag for anything unknown (an old deed). */
    public static HorseGrade of(String key) {
        for (var grade : values()) {
            if (grade.key().equals(key)) {
                return grade;
            }
        }
        return NAG;
    }
}
