package com.devscafe.citymustgrow.core.village;

import java.util.Arrays;
import java.util.function.Predicate;

/**
 * How the village is faring now, in a word (decision {@code historia-das-vilas.md} §4): what the
 * board, the book and the chronicle say of it. The first condition whose signs hold, in the order
 * declared, is the village's.
 */
public enum Condition {
    /** Rationing: the village is short of food now. */
    IN_CRISIS(signs -> signs.rationing()),
    /** Short of its own level, or living through hard times: it is losing ground. */
    DECLINING(signs -> signs.shortDays() > 0 || signs.hardDays() > 0),
    /** Fallen from a higher level, and holding where it fell to. */
    DIMINISHED(signs -> signs.level() < signs.peak()),
    /** Doing well: prosperity of {@link #FLOURISHING_FROM} or more. */
    FLOURISHING(signs -> signs.prosperity() >= Condition.FLOURISHING_FROM),
    STABLE(signs -> true);

    /** The prosperity from which a village flourishes. */
    public static final int FLOURISHING_FROM = 60;

    /** What the condition is read from. */
    public record Signs(boolean rationing, int shortDays, int hardDays, int level, int peak, int prosperity) {
    }

    private final Predicate<Signs> holds;

    Condition(Predicate<Signs> holds) {
        this.holds = holds;
    }

    public static Condition of(Signs signs) {
        return Arrays.stream(values()).filter(condition -> condition.holds.test(signs)).findFirst().orElse(STABLE);
    }

    /** The village's signs, with its {@code prosperity} worked out by whoever knows its diet. */
    public static Condition of(Village village, int prosperity) {
        var fortune = village.life().fortune();
        return of(new Signs(village.life().rationing(), fortune.shortDays(), fortune.hardDays(), village.level(),
                fortune.peak(), prosperity));
    }

    /** The key a front end translates: {@code in_crisis}, {@code declining}... */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
