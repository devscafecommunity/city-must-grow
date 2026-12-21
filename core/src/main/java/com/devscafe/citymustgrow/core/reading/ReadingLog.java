package com.devscafe.citymustgrow.core.reading;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.progression.Perk;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * One player's reading (decision livros §3-5): the book under way (as last seen: the bookmark in
 * the book is the truth), the books read, the perks books unlocked, and how many readings were begun
 * (the next bookmark's number). Immutable: every step gives a new log.
 *
 * <p>A use of a book is judged by the first {@link Rule} that holds; a book finished teaches its
 * skill and rolls, once, its chance of unlocking a perk the pair had locked.
 */
public record ReadingLog(Optional<Current> current, List<String> finished, List<String> perks, long copies) {

    public static final ReadingLog NEW = new ReadingLog(Optional.empty(), List.of(), List.of(), 0);
    private static final long CENTI = 100;
    private static final int HUNDRED = 100;

    /** The book under way: which, which reading, how far as last seen, and how far it goes. */
    public record Current(String book, long copy, int read, int total) {

        public Current {
            Objects.requireNonNull(book, "book");
        }
    }

    /** What a use of a book does. */
    public enum Use {
        /** No such book in the data packs (removed by a reload): its pages are blank. */
        BLANK,
        /** The reading system is switched off. */
        OFF,
        /** Read already: it teaches nothing twice (its quote is shown again). */
        KNOWN,
        /** Every page read: the book is closed, it teaches and rolls. */
        FINISH,
        /** The book under way: how far, and how long to go. */
        PROGRESS,
        /** One of the reader's own, put down for another: taken up where its bookmark is. */
        RESUME,
        /** A book begun from the first page (a new one, or someone else's bookmark in it). */
        START
    }

    /** What a rule looks at. */
    @FunctionalInterface
    private interface Check {
        boolean holds(ReadingLog log, Optional<Book> book, UUID reader, Optional<Bookmark> mark, boolean enabled);
    }

    private record Rule(Use use, Check check) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule(Use.BLANK, (log, book, reader, mark, enabled) -> book.isEmpty()),
            new Rule(Use.OFF, (log, book, reader, mark, enabled) -> !enabled),
            new Rule(Use.KNOWN, (log, book, reader, mark, enabled) -> log.finished.contains(book.orElseThrow().id())),
            new Rule(Use.FINISH, (log, book, reader, mark, enabled) -> mine(mark, reader) && mark.orElseThrow().ready()),
            new Rule(Use.PROGRESS, (log, book, reader, mark, enabled) -> mine(mark, reader)
                    && log.current.filter(current -> current.copy() == mark.orElseThrow().copy()).isPresent()),
            new Rule(Use.RESUME, (log, book, reader, mark, enabled) -> mine(mark, reader)));

    /** The log after a book was opened, and the bookmark to put in it. */
    public record Opened(ReadingLog log, Bookmark mark) {
    }

    /** What finishing a book did: the log and sheet after it, the perk unlocked if the roll won, the skills that rose. */
    public record Study(ReadingLog log, Sheet sheet, Optional<String> perk, List<Skill> raised) {
    }

    public ReadingLog {
        Objects.requireNonNull(current, "current");
        finished = List.copyOf(finished);
        perks = List.copyOf(perks);
    }

    private static boolean mine(Optional<Bookmark> mark, UUID reader) {
        return mark.filter(found -> found.of(reader)).isPresent();
    }

    /** What a use of {@code book} (empty: unknown) with {@code mark} in it does for {@code reader}. */
    public Use decide(Optional<Book> book, UUID reader, Optional<Bookmark> mark, boolean enabled) {
        return RULES.stream().filter(rule -> rule.check().holds(this, book, reader, mark, enabled)).map(Rule::use)
                .findFirst().orElse(Use.START);
    }

    /** {@code reader} opens {@code book}: their own bookmark is taken up where it was, any other is replaced by a new one. */
    public Opened open(Book book, UUID reader, Optional<Bookmark> mark) {
        var own = mark.filter(found -> found.of(reader));
        long copies = own.isPresent() ? this.copies : this.copies + 1;
        var bookmark = own.orElseGet(() -> new Bookmark(reader, copies, 0, book.readingTicks()));
        var current = new Current(book.id(), bookmark.copy(), bookmark.read(), bookmark.total());
        return new Opened(new ReadingLog(Optional.of(current), finished, perks, copies), bookmark);
    }

    /** The bookmark of the book under way was seen at {@code mark}: the log follows it. Any other changes nothing. */
    public ReadingLog seen(Bookmark mark) {
        return current.filter(found -> found.copy() == mark.copy() && found.read() != mark.read())
                .map(found -> new ReadingLog(Optional.of(new Current(found.book(), found.copy(), mark.read(), found.total())),
                        finished, perks, copies))
                .orElse(this);
    }

    /** Whether {@code book} was read. */
    public boolean read(String book) {
        return finished.contains(book);
    }

    /**
     * {@code book} is closed, every page read: its skill learns its experience, the roll may unlock
     * one perk of that skill which the pair had locked (not one a book gave already), it is logged
     * read, and it stops being the book under way if it was.
     */
    public Study finish(Book book, Sheet sheet, PerkTree tree, SimRandom random) {
        var learned = learn(sheet, book.skill(), book.xp());
        var locked = tree.of(book.skill()).stream().map(Perk::id)
                .filter(id -> !perks.contains(id) && sheet.verdict(tree, id) == Sheet.Verdict.PAIR_TAKEN).toList();
        Optional<String> perk = locked.isEmpty() || random.nextInt(HUNDRED) >= book.perkChance()
                ? Optional.empty() : Optional.of(locked.get(random.nextInt(locked.size())));
        var morePerks = new ArrayList<>(perks);
        perk.ifPresent(morePerks::add);
        var moreRead = new ArrayList<>(finished);
        moreRead.add(book.id());
        var still = current.filter(found -> !found.book().equals(book.id()));
        var raised = learned.level(book.skill()) > sheet.level(book.skill()) ? List.of(book.skill()) : List.<Skill>of();
        return new Study(new ReadingLog(still, moreRead, morePerks, copies), learned, perk, raised);
    }

    private static Sheet learn(Sheet sheet, Skill skill, long xp) {
        var centi = new EnumMap<Skill, Long>(Skill.class);
        centi.putAll(sheet.centiXp());
        centi.merge(skill, xp * CENTI, Long::sum);
        return new Sheet(centi, sheet.perks(), sheet.tallies());
    }

    /**
     * The roll of {@code player} closing {@code book} in a world of {@code seed}, after {@code read}
     * books: the same every time for the same four, so a reload never rerolls it.
     */
    public static SimRandom roll(long seed, UUID player, String book, int read) {
        long name = 0;
        for (byte b : book.getBytes(StandardCharsets.UTF_8)) {
            name = name * 31 + b;
        }
        return SimRandom.seeded(seed).fork(player.getMostSignificantBits()).fork(player.getLeastSignificantBits()).fork(name)
                .fork(read);
    }
}
