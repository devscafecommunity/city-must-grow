package com.devscafe.citymustgrow.core.chronicle;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Chronicle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tells a village's days, oldest first, as pages of prose (decision {@code lore-e-cronicas.md}).
 * A day is written by {@link #SECTIONS}, in order: its sky and mood, the foes that came, who fell
 * and how, those who died unseen, what the chronicle wrote of it, and a closing line in the
 * village's voice. A run of quiet days (nothing came, nobody fell, nothing written) folds into one
 * page. Each beat's wording is drawn from the village's seed and the day, never the one it had the
 * day before, so the same days always read the same and no two days running read alike.
 */
public final class DayComposer {

    /** Chronicle key of deaths the census counted (named or not). */
    public static final String DIED = "died";

    /** A day to tell: what its ledger kept (if anyone looked), what its chronicle wrote, and its voice. */
    public record Day(long day, Optional<DayLedger> ledger, List<Chronicle.Entry> entries, Tone tone) {

        public Day {
            entries = List.copyOf(entries);
        }

        boolean quiet() {
            return entries.isEmpty() && ledger.map(kept -> kept.foes().isEmpty() && kept.fallen().isEmpty()).orElse(true);
        }
    }

    /** What a section reads to write its phrases. */
    private record Scene(Day day, DayLedger ledger, Map<String, Long> facts, Mood mood, Chooser chooser) {
    }

    private static final List<Function<Scene, List<Phrase>>> SECTIONS = List.of(
            DayComposer::opening, DayComposer::attack, DayComposer::fallen, DayComposer::unseen,
            DayComposer::facts, DayComposer::closing);

    private DayComposer() {
    }

    /** The pages of {@code days} (oldest first, one per day number), oldest first. */
    public static List<Page> compose(long seed, List<Day> days) {
        var chooser = new Chooser(seed);
        var pages = new ArrayList<Page>();
        for (int i = 0; i < days.size(); ) {
            var day = days.get(i);
            int end = day.quiet() ? quietRun(days, i) : i + 1;
            pages.add(day.quiet() ? quiet(day, days.get(end - 1), chooser) : told(day, chooser));
            i = end;
        }
        return List.copyOf(pages);
    }

    /** The end (exclusive) of the run of quiet days that starts at {@code start}: following days, same voice. */
    private static int quietRun(List<Day> days, int start) {
        int end = start + 1;
        while (end < days.size() && days.get(end).quiet() && days.get(end).tone() == days.get(start).tone()
                && days.get(end).day() == days.get(end - 1).day() + 1) {
            end++;
        }
        return end;
    }

    private static Page quiet(Day first, Day last, Chooser chooser) {
        chooser.turn(first.day());
        return new Page(first.day(), last.day(), first.tone(), List.of(Phrase.of(chooser.pick(Beats.quiet(first.tone())))));
    }

    private static Page told(Day day, Chooser chooser) {
        chooser.turn(day.day());
        var ledger = day.ledger().orElse(DayLedger.of(day.day()));
        var scene = new Scene(day, ledger, facts(day.entries()), Mood.of(ledger, day.entries()), chooser);
        var phrases = SECTIONS.stream().flatMap(section -> section.apply(scene).stream()).toList();
        return new Page(day.day(), day.day(), day.tone(), phrases);
    }

    /** The day's entries by key, two of the same added up (or the later level kept), in the order first written. */
    private static Map<String, Long> facts(List<Chronicle.Entry> entries) {
        var facts = new LinkedHashMap<String, Long>();
        entries.forEach(entry -> facts.merge(entry.key(), entry.amount(), Beats.fact(entry.key())
                .map(Beats.Fact::shape).orElse(Shape.NUMBER)::merge));
        return facts;
    }

    private static List<Phrase> opening(Scene scene) {
        var beat = scene.ledger().seen() ? Beats.sky(scene.ledger().sky(), scene.mood(), scene.day().tone())
                : Beats.opening(scene.mood(), scene.day().tone());
        return List.of(Phrase.of(scene.chooser().pick(beat)));
    }

    private static List<Phrase> attack(Scene scene) {
        var ledger = scene.ledger();
        if (ledger.foes().isEmpty()) {
            return List.of();
        }
        var phrases = new ArrayList<Phrase>();
        phrases.add(Phrase.of(scene.chooser().pick(Beats.attack(ledger.night(), ledger.foeCount())),
                Arg.foes(ledger.foesInOrder())));
        if (ledger.repelled() > 0) {
            phrases.add(Phrase.of(scene.chooser().pick(Beats.REPELLED), Arg.number(ledger.repelled())));
        }
        return phrases;
    }

    /** The fallen, guards first, one phrase per way they died, in the order the first of each fell. */
    private static List<Phrase> fallen(Scene scene) {
        var phrases = new ArrayList<Phrase>();
        for (var guard : List.of(true, false)) {
            var byCause = scene.ledger().fallen().stream().filter(who -> who.guard() == guard)
                    .collect(Collectors.groupingBy(Fallen::cause, LinkedHashMap::new,
                            Collectors.mapping(Fallen::name, Collectors.toList())));
            byCause.forEach((cause, names) -> phrases.add(Phrase.of(scene.chooser().pick(Beats.fallen(guard, names.size())),
                    Arg.names(names), Arg.cause(cause))));
        }
        return phrases;
    }

    /** Deaths the census counted beyond those named. */
    private static List<Phrase> unseen(Scene scene) {
        long unseen = scene.facts().getOrDefault(DIED, 0L) - scene.ledger().fallen().size();
        return unseen <= 0 ? List.of()
                : List.of(Phrase.of(scene.chooser().pick(Beats.unseen(unseen)), Arg.number(unseen)));
    }

    /** What the chronicle wrote: in prose where there is some, else its own line. */
    private static List<Phrase> facts(Scene scene) {
        return scene.facts().entrySet().stream()
                .filter(fact -> !fact.getKey().equals(DIED))
                .map(fact -> Beats.fact(fact.getKey())
                        .map(known -> new Phrase(scene.chooser().pick(known.beat(fact.getValue())),
                                known.shape().args(fact.getValue())))
                        .orElseGet(() -> Phrase.of(LEGACY + fact.getKey(), Arg.number(fact.getValue()))))
                .toList();
    }

    /** The key prefix of an entry told by its own chronicle line. */
    public static final String LEGACY = "citymustgrow.chronicle.";

    private static List<Phrase> closing(Scene scene) {
        return List.of(Phrase.of(scene.chooser().pick(Beats.closing(scene.day().tone(), scene.mood()))));
    }

    /**
     * Draws a beat's wording from the seed, the day and the beat, never the wording the same beat
     * had on the day told before.
     */
    private static final class Chooser {

        private final SimRandom root;
        private long day;
        private Map<String, Integer> before = new TreeMap<>();
        private Map<String, Integer> today = new TreeMap<>();

        Chooser(long seed) {
            root = SimRandom.seeded(seed);
        }

        void turn(long next) {
            if (!today.isEmpty()) {
                before = today;
                today = new TreeMap<>();
            }
            day = next;
        }

        String pick(Beat beat) {
            int drawn = root.fork(day).fork(beat.id().hashCode()).nextInt(beat.variants());
            int variant = before.getOrDefault(beat.id(), -1) == drawn ? (drawn + 1) % beat.variants() : drawn;
            today.put(beat.id(), variant);
            return beat.key(variant);
        }
    }
}
