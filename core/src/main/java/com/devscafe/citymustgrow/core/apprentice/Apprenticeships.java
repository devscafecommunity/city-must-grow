package com.devscafe.citymustgrow.core.apprentice;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The rules of apprenticeship (decision aprendizes). A player has one apprenticeship at a time and
 * may begin another craft only with the profession of the current one; a chapter's goals are met by
 * {@link CraftEvent}s and the chapter is ended with the master ({@link #report}); leaving costs
 * days before any master takes the player on again. Pure: each method answers with the ledger as
 * it is afterwards.
 */
public final class Apprenticeships {

    /** What a master answers to someone asking to be taken on. */
    public enum Verdict {
        /** Taken on from the first chapter. */
        TAKEN_ON,
        /** Taken back after having left, at the first chapter of the rank kept. */
        TAKEN_BACK,
        /** Already this master's. */
        YOURS,
        /** Of this craft under a master who is gone: this one takes over, at the same chapter. */
        NEW_MASTER,
        /** Of this craft under another master who is still there. */
        ANOTHERS,
        /** Bound to another craft until its profession is obtained. */
        BOUND,
        /** Already has this profession. */
        MASTERED,
        /** Left a master too few days ago. */
        TOO_SOON,
        /** Not well enough thought of in the village. */
        UNWELCOME;

        public boolean taken() {
            return this == TAKEN_ON || this == TAKEN_BACK || this == NEW_MASTER;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** A master's answer, and the ledger after it. {@code line} is the lang key of what the master says. */
    public record Answer(Verdict verdict, Ledger ledger, String line) {
    }

    /**
     * What an event came to.
     *
     * @param met     the goals it completed
     * @param remarks the remarks it drew from the master, each for the first time
     * @param ready   whether the chapter now only waits for the master
     */
    public record Progress(Ledger ledger, List<String> met, List<String> remarks, boolean ready) {

        public boolean moved(Ledger before) {
            return !ledger.equals(before);
        }
    }

    /** How reporting to the master went. */
    public enum Report {
        /** Something is still to do. */
        NOT_YET,
        /** The chapter must be settled by one of its choices. */
        CHOOSE,
        /** The chapter ended and the next began. */
        NEXT,
        /** The last chapter ended: the profession is the player's. */
        MASTERED,
        /** No apprenticeship of this craft. */
        NOTHING
    }

    /** A report's outcome: the chapter ended (if one did), how it was settled, and the rank it gave. */
    public record Reported(Report report, Ledger ledger, Optional<Chapter> ended, Optional<Chapter.Option> option,
                           Optional<Rank> rank) {

        static Reported of(Report report, Ledger ledger) {
            return new Reported(report, ledger, Optional.empty(), Optional.empty(), Optional.empty());
        }
    }

    private Apprenticeships() {
    }

    /**
     * Asks {@code master} of {@code village} to be taken on in {@code craft} on {@code day}.
     *
     * @param standing   the player's standing with the village
     * @param masterGone whether the master the player is bound to (if any) is dead, gone or of another trade
     */
    public static Answer ask(Ledger ledger, Craft craft, String master, String village, long day, int standing,
                             boolean masterGone) {
        if (ledger.current().isPresent()) {
            var now = ledger.current().get();
            if (!now.craft().equals(craft.id())) {
                return new Answer(Verdict.BOUND, ledger, craft.key("refuse.bound"));
            }
            if (now.master().equals(master)) {
                return new Answer(Verdict.YOURS, ledger, craft.key(chapter(craft, now).id() + ".brief"));
            }
            if (!masterGone) {
                return new Answer(Verdict.ANOTHERS, ledger, craft.key("refuse.anothers"));
            }
            return new Answer(Verdict.NEW_MASTER, ledger.with(now.under(master, village)), craft.key("new_master"));
        }
        if (ledger.mastered(craft.id())) {
            return new Answer(Verdict.MASTERED, ledger, craft.key("colleague"));
        }
        if (day < ledger.freeFrom()) {
            return new Answer(Verdict.TOO_SOON, ledger, craft.key("refuse.too_soon"));
        }
        if (standing < craft.minStanding()) {
            return new Answer(Verdict.UNWELCOME, ledger, craft.key("refuse.unwelcome"));
        }
        var kept = ledger.rank(craft.id());
        boolean back = kept != Rank.NONE;
        int first = back ? craft.firstOf(kept) : 0;
        var taken = new Apprenticeship(craft.id(), master, village, first, java.util.Map.of(), day, day, false,
                java.util.Map.of(), List.of());
        var next = new Ledger(Optional.of(taken), ledger.ranks(), ledger.freeFrom()).ranked(craft.id(), Rank.APPRENTICE);
        return new Answer(back ? Verdict.TAKEN_BACK : Verdict.TAKEN_ON, next, craft.key(back ? "taken_back" : "taken_on"));
    }

    /** The chapter an apprenticeship is at. */
    public static Chapter chapter(Craft craft, Apprenticeship now) {
        return craft.chapters().get(Math.min(now.chapter(), craft.chapters().size() - 1));
    }

    /** The goals the player is at, in order. */
    public static List<Goal> goals(Craft craft, Apprenticeship now) {
        return chapter(craft, now).asked(now.without());
    }

    /** Whether every goal of the chapter is met: only the master is waited for. */
    public static boolean ready(Craft craft, Apprenticeship now) {
        for (var goal : goals(craft, now)) {
            if (now.progress(goal.id()) < goal.count()) {
                return false;
            }
        }
        return true;
    }

    /** Counts {@code done} toward the goals of the chapter the player is at in {@code craft}. */
    public static Progress record(Ledger ledger, Craft craft, CraftEvent done) {
        if (ledger.current().isEmpty() || !ledger.current().get().craft().equals(craft.id())) {
            return new Progress(ledger, List.of(), List.of(), false);
        }
        var now = ledger.current().get();
        var chapter = chapter(craft, now);
        var progress = new TreeMap<>(now.progress());
        var met = new ArrayList<String>();
        boolean earlier = true;
        for (var goal : goals(craft, now)) {
            int had = progress.getOrDefault(goal.id(), 0);
            if (had < goal.count() && (earlier || !goal.ordered()) && goal.counts(done)) {
                had++;
                progress.put(goal.id(), had);
                if (had >= goal.count()) {
                    met.add(goal.id());
                }
            }
            earlier &= had >= goal.count();
        }
        var said = new ArrayList<>(now.remarked());
        var remarks = new ArrayList<String>();
        for (var remark : chapter.remarks()) {
            String name = chapter.id() + "/" + remark.id();
            if (!said.contains(name) && remark.counts(done)) {
                said.add(name);
                remarks.add(remark.id());
            }
        }
        var after = now.with(progress, said);
        return new Progress(ledger.with(after), met, remarks, ready(craft, after));
    }

    /**
     * Reports to the master on {@code day}: with every goal met the chapter ends ({@code choice}
     * settles one that has a choice), its rank is gained and the next begins, or the profession is
     * obtained and the player is free for another craft.
     */
    public static Reported report(Ledger ledger, Craft craft, long day, String choice) {
        if (ledger.current().isEmpty() || !ledger.current().get().craft().equals(craft.id())) {
            return Reported.of(Report.NOTHING, ledger);
        }
        var now = ledger.current().get();
        var chapter = chapter(craft, now);
        if (!ready(craft, now)) {
            return Reported.of(Report.NOT_YET, ledger);
        }
        Optional<Chapter.Option> option = Optional.empty();
        var settled = new TreeMap<>(now.choices());
        if (chapter.choice().isPresent()) {
            option = chapter.choice().get().option(choice == null ? "" : choice);
            if (option.isEmpty()) {
                return Reported.of(Report.CHOOSE, ledger);
            }
            settled.put(chapter.id(), option.get().id());
        }
        Optional<Rank> rank = chapter.grants() == Rank.NONE ? Optional.empty() : Optional.of(chapter.grants());
        var ranked = rank.map(gained -> ledger.ranked(craft.id(), gained)).orElse(ledger);
        if (now.chapter() + 1 >= craft.chapters().size()) {
            var free = new Ledger(Optional.empty(), ranked.ranked(craft.id(), Rank.MASTER).ranks(), ranked.freeFrom());
            return new Reported(Report.MASTERED, free, Optional.of(chapter), option, Optional.of(Rank.MASTER));
        }
        return new Reported(Report.NEXT, ranked.with(now.at(now.chapter() + 1, day, settled)), Optional.of(chapter), option, rank);
    }

    /**
     * Leaves the master on {@code day}: the rank reached is kept, the chapters of that rank are done
     * again on coming back, and no master takes the player on before {@link Craft#abandonDays} days.
     */
    public static Ledger abandon(Ledger ledger, Craft craft, long day) {
        if (ledger.current().isEmpty() || !ledger.current().get().craft().equals(craft.id())) {
            return ledger;
        }
        var now = ledger.current().get();
        return new Ledger(Optional.empty(), ledger.ranked(craft.id(), craft.rankAt(now.chapter())).ranks(),
                Math.max(ledger.freeFrom(), day + craft.abandonDays()));
    }

    /** Whether the chapter's days ran out by {@code day}. */
    public static boolean late(Ledger ledger, Craft craft, long day) {
        if (ledger.current().isEmpty() || !ledger.current().get().craft().equals(craft.id())) {
            return false;
        }
        var now = ledger.current().get();
        int days = chapter(craft, now).days();
        return days > 0 && !ready(craft, now) && day > now.chapterSince() + days;
    }

    /** Begins a chapter whose days ran out again on {@code day}: what was made for it no longer counts. */
    public static Ledger again(Ledger ledger, Craft craft, long day) {
        if (!late(ledger, craft, day)) {
            return ledger;
        }
        var now = ledger.current().get();
        return ledger.with(new Apprenticeship(now.craft(), now.master(), now.village(), now.chapter(), java.util.Map.of(),
                now.since(), day, now.without(), now.choices(), now.remarked()));
    }

    /**
     * Has the chapter done by its {@link Chapter#otherwise} goals, when the world lacks what it
     * needs (no other village with a master): what was done toward the first goals is dropped.
     */
    public static Ledger without(Ledger ledger, Craft craft) {
        if (ledger.current().isEmpty() || !ledger.current().get().craft().equals(craft.id())) {
            return ledger;
        }
        var now = ledger.current().get();
        if (now.without() || chapter(craft, now).otherwise().isEmpty()) {
            return ledger;
        }
        return ledger.with(now.doneWithout());
    }

    /** The rank the player holds in {@code craft} for what a rank gives (fittings, prices, greetings). */
    public static Rank rank(Ledger ledger, String craft) {
        return ledger.rank(craft);
    }
}
