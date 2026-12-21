package com.devscafe.citymustgrow.core.power;

/**
 * How much weaker one group is than another (decision bandidos-e-desvantagem §2.3): the base-2
 * logarithm of the ratio of their {@link Strength strengths}, held within {@link #LIMIT}.
 *
 * <ul>
 *   <li>0: even. +1: they are twice our strength. -1: we are twice theirs.</li>
 *   <li>Antisymmetric: {@code of(a, b) == -of(b, a)}.</li>
 *   <li>Monotonic: one more on their side (or a better armed one) never lowers it; one more on ours
 *       never raises it.</li>
 *   <li>No one on our side against someone: {@code +LIMIT}; no one on theirs: {@code -LIMIT}; no one
 *       on either: 0.</li>
 * </ul>
 */
public final class Disadvantage {

    /** It is never more than this either way: past 256 times the strength, lost is lost. */
    public static final double LIMIT = 8;

    private Disadvantage() {
    }

    /** The disadvantage of {@code us} against {@code them}. */
    public static double of(Strength us, Strength them) {
        double ours = us.value();
        double theirs = them.value();
        if (ours <= 0 || theirs <= 0) {
            return ours <= 0 && theirs <= 0 ? 0 : ours <= 0 ? LIMIT : -LIMIT;
        }
        return Math.clamp(Math.log(theirs / ours) / Math.log(2), -LIMIT, LIMIT);
    }
}
