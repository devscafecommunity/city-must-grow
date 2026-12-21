package com.devscafe.citymustgrow.core.power;

import java.util.Collection;

/**
 * A group's strength by Lanchester's square law (decision bandidos-e-desvantagem §2.2): its
 * number times the sum of its fighters' might, that is its number squared times its mean might. In
 * a fight of all against all numbers count squared: two middling men are worth more than one hero.
 *
 * @param count     how many fight
 * @param sumOfMight the sum of their might
 */
public record Strength(int count, double sumOfMight) {

    /** No one. */
    public static final Strength NONE = new Strength(0, 0);

    public Strength {
        if (count < 0 || !(sumOfMight >= 0)) {
            throw new IllegalArgumentException("a strength is never negative: " + count + ", " + sumOfMight);
        }
    }

    /** The strength of {@code fighters}. */
    public static Strength of(Collection<Fighter> fighters) {
        return new Strength(fighters.size(), fighters.stream().mapToDouble(Fighter::might).sum());
    }

    /** Number times the sum of might. */
    public double value() {
        return count * sumOfMight;
    }

    /** Their mean might; 0 for no one. */
    public double meanMight() {
        return count == 0 ? 0 : sumOfMight / count;
    }

    /** This group and {@code other} as one. */
    public Strength with(Strength other) {
        return new Strength(count + other.count, sumOfMight + other.sumOfMight);
    }
}
