package com.devscafe.citymustgrow.core.chronicle;

import com.devscafe.citymustgrow.core.village.Chronicle;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Whether a day was good, calm, bad, or one of a terrible night: the sum of what each fact weighs
 * ({@link #WEIGHTS}), and a night attack that took someone or came in strength.
 */
public enum Mood {
    GOOD, CALM, BAD, NIGHT;

    private static final List<Mood> BY_SIGN = List.of(BAD, CALM, GOOD);

    /** Foes that make a night attack terrible even when no one fell. */
    public static final int NIGHT_FOES = 3;

    /** What each chronicle entry weighs on the day's mood; any other weighs nothing. */
    static final Map<String, Integer> WEIGHTS = Map.ofEntries(
            Map.entry("born", 1), Map.entry("level_up", 3), Map.entry("settlers_arrived", 1),
            Map.entry("hard_times_end", 2), Map.entry("rationing_ends", 2), Map.entry("merged", 1),
            Map.entry("crowned", 3), Map.entry("joined_kingdom", 1), Map.entry("colony_founded", 2),
            Map.entry("colony_built", 2), Map.entry("colony_arrived", 1), Map.entry("caravan_windfall", 1),
            Map.entry("wedding", 1), Map.entry("wedding_noble", 1), Map.entry("wedding_arranged", 1),
            Map.entry("wedding_abroad", 1), Map.entry("wedding_alliance", 2), Map.entry("eloped_back", 1),
            Map.entry("level_down", -3), Map.entry("hard_times_begin", -2), Map.entry("left_hard_times", -2),
            Map.entry("rationing_begins", -2), Map.entry("left_hungry", -2), Map.entry("emptied", -3),
            Map.entry("died", -2), Map.entry("colony_lost", -2), Map.entry("wedding_feud", -1),
            Map.entry("colony_search_failed", -1), Map.entry("realm_founded", 3), Map.entry("realm_decree_feast", 2),
            Map.entry("realm_complaints", -1), Map.entry("realm_famine", -3), Map.entry("realm_riot", -2),
            Map.entry("realm_revolt_crushed", -2), Map.entry("realm_revolt", -3));

    /** The mood of a day with this {@code ledger} and these {@code entries}. */
    public static Mood of(DayLedger ledger, List<Chronicle.Entry> entries) {
        if (ledger.night() && (!ledger.fallen().isEmpty() || ledger.foeCount() >= NIGHT_FOES)) {
            return NIGHT;
        }
        int score = entries.stream().mapToInt(entry -> WEIGHTS.getOrDefault(entry.key(), 0)).sum()
                - 2 * ledger.fallen().size() - (ledger.foeCount() >= NIGHT_FOES ? 1 : 0);
        return BY_SIGN.get(Integer.signum(score) + 1);
    }

    /** The mood a closing line is chosen by: a terrible night closes as a bad day. */
    public Mood closing() {
        return this == NIGHT ? BAD : this;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
