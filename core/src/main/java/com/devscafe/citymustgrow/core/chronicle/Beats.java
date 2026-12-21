package com.devscafe.citymustgrow.core.chronicle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Every beat a page can have, and how many wordings each has: the table the composer reads and the
 * languages must fill. Adding a wording is one number here and one line per language.
 */
public final class Beats {

    /** Foes in sight from which an attack is a band, and from which a horde. */
    static final long BAND = 3;
    static final long HORDE = 10;

    /** A chronicle entry told in prose: its shape, its wordings, and whether one and many read apart. */
    record Fact(String key, Shape shape, int variants, boolean counted) {

        Beat beat(long amount) {
            return new Beat("fact." + key + (counted ? amount == 1 ? ".one" : ".many" : ""), variants);
        }

        List<Beat> beats() {
            return counted ? List.of(beat(1), beat(2)) : List.of(beat(0));
        }
    }

    /** The entries told in prose; any other is told by its own chronicle line. */
    static final Map<String, Fact> FACTS = Map.ofEntries(
            fact("born", Shape.NUMBER, 2, true),
            fact("level_up", Shape.LEVEL, 3, false),
            fact("level_down", Shape.FALL, 3, false),
            fact("settlers_arrived", Shape.NUMBER, 2, true),
            fact("hard_times_begin", Shape.NONE, 2, false),
            fact("hard_times_end", Shape.NONE, 2, false),
            fact("left_hard_times", Shape.NUMBER, 2, true),
            fact("rationing_begins", Shape.NONE, 2, false),
            fact("rationing_ends", Shape.NONE, 2, false),
            fact("left_hungry", Shape.NUMBER, 2, true),
            fact("emptied", Shape.NONE, 2, false),
            fact("merged", Shape.NUMBER, 2, false),
            fact("crowned", Shape.NUMBER, 2, false),
            fact("caravan_windfall", Shape.NONE, 2, false),
            fact("chain_crafted", Shape.NUMBER, 2, false),
            fact("colony_departs", Shape.NUMBER, 2, false),
            fact("colony_founded", Shape.NONE, 2, false),
            fact("realm_founded", Shape.NONE, 2, false),
            fact("realm_complaints", Shape.NONE, 2, false),
            fact("realm_famine", Shape.NUMBER, 2, true),
            fact("realm_riot", Shape.NONE, 2, false),
            fact("realm_revolt_crushed", Shape.NONE, 2, false),
            fact("realm_revolt", Shape.NONE, 2, false),
            fact("quest_hideout", Shape.NONE, 2, false),
            fact("quest_raid", Shape.NONE, 2, false),
            fact("quest_hunt", Shape.NONE, 2, false),
            fact("quest_famine", Shape.NONE, 2, false),
            fact("quest_letter", Shape.NONE, 2, false),
            fact("quest_tale", Shape.NONE, 2, false));

    private Beats() {
    }

    private static Map.Entry<String, Fact> fact(String key, Shape shape, int variants, boolean counted) {
        return Map.entry(key, new Fact(key, shape, variants, counted));
    }

    static Optional<Fact> fact(String key) {
        return Optional.ofNullable(FACTS.get(key));
    }

    /** The day's opening, under its sky; an abandoned village's sky is the same whatever the mood. */
    static Beat sky(Sky sky, Mood mood, Tone tone) {
        if (tone == Tone.ABANDONED) {
            return new Beat("sky." + sky.key() + ".empty", 2);
        }
        return new Beat("sky." + sky.key() + "." + mood.key(), sky == Sky.CLEAR ? 3 : 2);
    }

    /** The opening of a day no one looked at the sky of (a day from before the ledger, or unwatched). */
    static Beat opening(Mood mood, Tone tone) {
        return new Beat("open." + (tone == Tone.ABANDONED ? "empty" : mood.key()), 2);
    }

    /** Foes came, by night or day, few, a band or a horde. */
    static Beat attack(boolean night, long foes) {
        var size = foes >= HORDE ? "horde" : foes >= BAND ? "band" : "few";
        return new Beat("attack." + (night ? "night" : "day") + "." + size, 2);
    }

    static final Beat REPELLED = new Beat("repelled", 2);

    /** One or more guards or villagers fell, the same way. */
    static Beat fallen(boolean guard, int count) {
        return new Beat("fallen." + (guard ? "guard" : "villager") + "." + (count == 1 ? "one" : "many"), 3);
    }

    /** People died that no one saw fall. */
    static Beat unseen(long count) {
        return new Beat("died." + (count == 1 ? "one" : "many"), 2);
    }

    static Beat closing(Tone tone, Mood mood) {
        return new Beat("close." + tone.key() + "." + mood.closing().key(), 2);
    }

    static Beat quiet(Tone tone) {
        return new Beat("quiet." + tone.key(), 3);
    }

    /** Every beat there is: what the languages must word. */
    public static List<Beat> all() {
        var all = new ArrayList<Beat>();
        for (var tone : Tone.values()) {
            for (var mood : Mood.values()) {
                Arrays.stream(Sky.values()).map(sky -> sky(sky, mood, tone)).forEach(all::add);
                if (mood != Mood.NIGHT) {
                    // A night attack is only known from a ledger, so a day with none never opens on one.
                    all.add(opening(mood, tone));
                }
                all.add(closing(tone, mood));
            }
            all.add(quiet(tone));
        }
        for (var night : List.of(true, false)) {
            List.of(1L, BAND, HORDE).forEach(foes -> all.add(attack(night, foes)));
            List.of(1, 2).forEach(count -> all.add(fallen(night, count)));
        }
        all.add(REPELLED);
        all.add(unseen(1));
        all.add(unseen(2));
        FACTS.values().forEach(fact -> all.addAll(fact.beats()));
        return all.stream().distinct().sorted(java.util.Comparator.comparing(Beat::id)).toList();
    }

    /** Every key the beats word: {@code citymustgrow.day.<id>.<n>}. */
    public static List<String> keys() {
        return all().stream()
                .flatMap(beat -> java.util.stream.IntStream.range(0, beat.variants()).mapToObj(beat::key))
                .toList();
    }
}
