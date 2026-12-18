package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Line.Kind;
import com.devscafe.citymustgrow.core.social.Line.Part;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Wedding;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What one of a village's people answers when a player talks with them about a {@link Topic}
 * (decision conversas-e-relacoes). The answer follows from how they stand with the player and from
 * what they know ({@link Facts}); among several things to say, which one is drawn from who they
 * are, the day and the topic, so the same question on the same day has the same answer.
 */
public final class Conversation {

    /** What a player may talk about. */
    public enum Topic {
        /** The latest of the village's chronicle. */
        NEWS,
        /** Other villages, and the dangers of the last days: from friendly on. */
        RUMOURS,
        /** What they do. */
        WORK,
        /** Their family: from neutral on. */
        FAMILY,
        /** How the village is doing, and what it wants built. */
        VILLAGE,
        /** A favour they ask of the player: from neutral on. */
        FAVOUR,
        /** Someone else of the village: a friend, a rival, family. From neutral on. */
        PEOPLE
    }

    /** What someone is doing when the player talks with them. */
    public enum Routine {
        /** Nothing that keeps them. */
        FREE,
        /** At their work: short with those they hardly know. */
        WORKING,
        /** Asleep: woken, they grumble. */
        ASLEEP
    }

    /** Someone else of the village, as a person knows them: by name, and what they are to them (kin). */
    public record Other(InhabitantId id, String name, Ambient.Kin kin) {

        public Other {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(kin, "kin");
        }
    }

    /** Talk of another village: its name, its level, whether it is a capital. */
    public record Rumour(String village, int level, boolean capital) {

        public Rumour {
            Objects.requireNonNull(village, "village");
        }
    }

    /** Something the village lacks that a favour may ask for: {@code count} of {@code item}. */
    public record Need(ResourceId item, int count) {

        public Need {
            Objects.requireNonNull(item, "item");
        }
    }

    /**
     * What the person knows, as the server gathers it.
     *
     * @param village    their village's name
     * @param job        their profession, or the office they serve; empty for none
     * @param serving    whether they serve an office
     * @param level      their profession level, 1 to 5 (0 serving)
     * @param child      whether a child
     * @param spouse     their spouse's name, if married
     * @param children   how many living children they have
     * @param parents    their parents' names
     * @param news       the village's chronicle, oldest first
     * @param rumours    other villages there is talk of
     * @param threats    hostiles seen about the village in the last days
     * @param deaths     the village's people killed in the last days
     * @param prosperity how well the village does, 0 to 100
     * @param rationing  whether the village rations its food
     * @param wanted     what the village wants built next, if anything
     * @param need       what a favour may ask for, if the village lacks anything
     * @param others     the village's other people, as this one knows them
     * @param routine    what they are doing
     * @param weddings   the marriages the village talks of (news and tales), the latest first
     * @param own        their own marriage as they tell it, if the village's register has it
     */
    public record Facts(String village, Optional<ResourceId> job, boolean serving, int level, boolean child,
                        Optional<String> spouse, int children, List<String> parents, List<Chronicle.Entry> news,
                        List<Rumour> rumours, long threats, long deaths, int prosperity, boolean rationing,
                        Optional<ResourceId> wanted, Optional<Need> need, List<Other> others, Routine routine,
                        List<Wedding.Told> weddings, Optional<Wedding.Told> own) {

        /** What a person knows, with no marriages to talk of. */
        public Facts(String village, Optional<ResourceId> job, boolean serving, int level, boolean child,
                     Optional<String> spouse, int children, List<String> parents, List<Chronicle.Entry> news,
                     List<Rumour> rumours, long threats, long deaths, int prosperity, boolean rationing,
                     Optional<ResourceId> wanted, Optional<Need> need, List<Other> others, Routine routine) {
            this(village, job, serving, level, child, spouse, children, parents, news, rumours, threats, deaths, prosperity,
                    rationing, wanted, need, others, routine, List.of(), Optional.empty());
        }

        public Facts(String village, Optional<ResourceId> job, boolean serving, int level, boolean child,
                     Optional<String> spouse, int children, List<String> parents, List<Chronicle.Entry> news,
                     List<Rumour> rumours, long threats, long deaths, int prosperity, boolean rationing,
                     Optional<ResourceId> wanted, Optional<Need> need) {
            this(village, job, serving, level, child, spouse, children, parents, news, rumours, threats, deaths, prosperity,
                    rationing, wanted, need, List.of(), Routine.FREE);
        }

        /** What weighs on their village. */
        public Mood mood() {
            return Mood.of(rationing, threats, deaths, prosperity);
        }

        public Facts {
            Objects.requireNonNull(village, "village");
            Objects.requireNonNull(job, "job");
            Objects.requireNonNull(spouse, "spouse");
            parents = List.copyOf(parents);
            news = List.copyOf(news);
            rumours = List.copyOf(rumours);
            Objects.requireNonNull(wanted, "wanted");
            Objects.requireNonNull(need, "need");
            others = List.copyOf(others);
            Objects.requireNonNull(routine, "routine");
            weddings = List.copyOf(weddings);
            Objects.requireNonNull(own, "own");
        }
    }

    /**
     * The player's marriage as their spouse lives it (decision vida-social-e-gente-propria §8.8): its
     * kind, how it fares today, the tale it makes (if any) and, for a widow or widower who married the
     * player, the name of the one they lost.
     */
    public record Wedded(Wedding.Kind kind, Wedding.Fate fate, Optional<Wedding.Tale> tale, Optional<String> former) {

        public Wedded {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(fate, "fate");
            Objects.requireNonNull(tale, "tale");
            Objects.requireNonNull(former, "former");
        }

        /** The marriage {@code wedding} as it fares on {@code day}; {@code former}, the name of a spouse lost before. */
        public static Wedded of(Wedding wedding, long day, Optional<String> former) {
            return new Wedded(wedding.kind(), wedding.fate(day), wedding.tale(day), former);
        }

        /**
         * How the spouse feels it, the last part of the line's key: for a love match, happy, content or
         * soured; for one of interest (arranged, convenience, cousins), grown fond, warming or cold; run
         * off, the family still estranged or forgiving.
         */
        public String how() {
            if (kind == Wedding.Kind.ELOPEMENT) {
                return tale.filter(Wedding.Tale.FORGIVEN::equals).isPresent() ? "forgiven" : "estranged";
            }
            if (kind.love()) {
                return switch (fate) {
                    case HAPPY -> "happy";
                    case CONTENT -> "content";
                    case UNHAPPY -> "soured";
                };
            }
            return switch (fate) {
                case HAPPY -> "grew_fond";
                case CONTENT -> "warming";
                case UNHAPPY -> "cold";
            };
        }
    }

    /**
     * What the player's spouse says of their marriage on {@code day} (§8.8): by its kind and how it
     * fares (an arranged spouse who started cold and grew fond, a love match gone sour, run off and the
     * family still angry...); remarried, now and then of the one they lost.
     */
    public static Line spouse(InhabitantId person, Wedded wedded, long day) {
        var random = draw(person, day, 520);
        if (wedded.kind() == Wedding.Kind.REMARRIAGE && wedded.former().isPresent() && random.nextInt(2) == 0) {
            return pick(random, TALK + "spouse.remarriage.memory", SPOUSE_MEMORY, Part.text(wedded.former().get()));
        }
        return pick(random, TALK + "spouse." + wedded.kind().key() + "." + wedded.how(), SPOUSE);
    }

    /** What they say, and a favour they now ask (only answering {@link Topic#FAVOUR}). */
    public record Answer(Line line, Optional<Favour> asked) {
    }

    /** News older than this many days is no news. */
    public static final long NEWS_DAYS = 7;
    /** A favour asks for at most this many of a thing. */
    public static final int MOST_ASKED = 32;
    /** A trade this skilled speaks as a master of it; this new to it, as a novice. */
    static final int MASTER = 5;
    static final int NOVICE = 1;

    static final String TALK = "citymustgrow.talk.";

    /**
     * How many ways each thing can be said: a line's key is its key here, a dot and which one. The
     * languages word every one of them (a test sweeps the answers and checks).
     */
    static final int REFUSE = 5;
    static final int CURT = 4;
    static final int NEWS = 6;
    static final int NEWS_NONE = 2;
    static final int RUMOURS_STRANGER = 3;
    static final int RUMOURS_THREATS = 2;
    static final int RUMOURS_DEATHS = 2;
    static final int RUMOURS_CAPITAL = 2;
    static final int RUMOURS_VILLAGE = 3;
    static final int RUMOURS_NONE = 3;
    static final int WORK_CHILD = 4;
    static final int WORK_NONE = 3;
    static final int WORK_TRADE = 3;
    static final int WORK_GENERIC = 2;
    static final int WORK_OFFICE = 2;
    static final int WORK_SERVING = 2;
    static final int WORK_MASTER = 2;
    static final int WORK_NOVICE = 2;
    static final int FAMILY = 3;
    static final int FAMILY_PARENTS = 2;
    static final int CONFIDE = 5;
    static final int VILLAGE_MOOD = 3;
    static final int VILLAGE_WANTS = 3;
    static final int VILLAGE_STANDING = 3;
    static final int FAVOUR_OPEN = 2;
    static final int FAVOUR_NONE = 3;
    static final int FAVOUR_ASK = 3;
    static final int FAVOUR_THANKS = 2;
    static final int FAVOUR_DONE = 3;
    static final int ASLEEP = 2;
    static final int MEMORY = 2;
    static final int KEEPSAKE = 3;
    static final int BUSY = 2;
    static final int PEOPLE_NONE = 2;
    static final int PEOPLE_KIN = 2;
    static final int PEOPLE_BOND = 4;
    static final int PEOPLE_NEUTRAL = 3;
    static final int FAMILY_WED = 3;
    /** A wedding that is news, told by its kind; one with a player from outside. */
    static final int WEDDING_NEWS = 3;
    static final int WEDDING_OUTSIDER = 3;
    /** A tale of an older marriage. */
    static final int TALE = 2;
    /** Their own marriage, by its kind and by its tale. */
    static final int FAMILY_MATCH = 2;
    static final int FAMILY_TALE = 2;
    /** A couple that ran off and is not back yet; a marriage with someone of another village. */
    static final int WEDDING_AWAY = 3;
    static final int WEDDING_ABROAD = 3;
    /** The player's spouse on their marriage, by its kind and how it fares; a widow remarried remembering the one lost. */
    static final int SPOUSE = 3;
    static final int SPOUSE_MEMORY = 3;
    /** Pressed into talking, they tell as they would to someone they are friendly with. */
    static final int YIELDED = 20;

    /** How a gift is taken. */
    public enum Gift {
        /** Nothing in hand. */
        NOTHING(2),
        /** Nothing they want. */
        REFUSED(3),
        LOVED(3),
        LIKED(3),
        PLAIN(2),
        DISLIKED(2);

        final int ways;

        Gift(int ways) {
            this.ways = ways;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private Conversation() {
    }

    /**
     * What {@code person}, standing so with the player ({@code relation}), answers about {@code topic}
     * on {@code day}; {@code open} is the favour they already asked, if any.
     */
    public static Answer answer(InhabitantId person, Relation relation, Topic topic, Facts facts, Optional<Favour> open,
                                long day) {
        var band = relation.band();
        var random = draw(person, day, topic.ordinal());
        if (band == Band.HOSTILE) {
            return said(pick(random, TALK + "refuse", REFUSE));
        }
        boolean personal = topic == Topic.FAMILY || topic == Topic.RUMOURS || topic == Topic.FAVOUR || topic == Topic.PEOPLE;
        if (band == Band.WARY && personal) {
            return said(pick(random, TALK + "curt", CURT));
        }
        // A confidant, now and then, tells what they would tell nobody else.
        if (band == Band.CONFIDANT && (topic == Topic.FAMILY || topic == Topic.VILLAGE) && random.nextInt(3) == 0) {
            return said(pick(random, TALK + "confide", CONFIDE, Part.text(facts.village())));
        }
        return switch (topic) {
            case NEWS -> said(news(person, facts, day, random));
            case RUMOURS -> said(band.atLeast(Band.FRIENDLY) ? rumours(facts, random)
                    : pick(random, TALK + "rumours.stranger", RUMOURS_STRANGER));
            case WORK -> said(work(facts, random));
            case FAMILY -> said(family(facts, random));
            case VILLAGE -> said(village(facts, random));
            case FAVOUR -> favour(facts, open, day, random);
            case PEOPLE -> said(people(person, facts, random));
        };
    }

    /**
     * A talk with {@code person}, all of it (decision conversas-e-relacoes, interactions): woken
     * from sleep they grumble; with something of the player's on their mind they bring it up first;
     * a friend now and then gives a keepsake of their trade; at their work they are short with those
     * they hardly know; else they answer the topic ({@link #answer}).
     */
    public static Encounter encounter(InhabitantId person, Relation relation, Ties ties, Topic topic, Facts facts,
                                      Optional<Favour> open, long day) {
        return encounter(person, relation, ties, topic, facts, open, day, false);
    }

    /**
     * As {@link #encounter(InhabitantId, Relation, Ties, Topic, Facts, Optional, long)}; {@code wed}:
     * the player is their spouse, who hears of the family as theirs and gets keepsakes more often.
     */
    public static Encounter encounter(InhabitantId person, Relation relation, Ties ties, Topic topic, Facts facts,
                                      Optional<Favour> open, long day, boolean wed) {
        return encounter(person, relation, ties, topic, facts, open, day, wed, Optional.empty());
    }

    /**
     * As {@link #encounter(InhabitantId, Relation, Ties, Topic, Facts, Optional, long, boolean)};
     * {@code marriage}, the player's marriage with them as the register has it: asked of the family,
     * they mostly speak of it, by its kind and how it fares ({@link #spouse}).
     */
    public static Encounter encounter(InhabitantId person, Relation relation, Ties ties, Topic topic, Facts facts,
                                      Optional<Favour> open, long day, boolean wed, Optional<Wedded> marriage) {
        var band = relation.band();
        var random = draw(person, day, 500 + topic.ordinal());
        var temper = Temper.of(person);
        if (band != Band.HOSTILE && facts.routine() == Routine.ASLEEP) {
            return Encounter.of(pick(random, TALK + "asleep." + temper.key(), ASLEEP));
        }
        var memory = ties.memory().filter(found -> found.fresh(day));
        if (band != Band.HOSTILE && memory.isPresent()) {
            var remembered = memory.get();
            var args = remembered.item().map(item -> new Part[] {Part.of(Kind.ITEM, item.toString())}).orElse(new Part[0]);
            return new Encounter(pick(random, TALK + "memory." + remembered.kind().key(), MEMORY, args), Optional.empty(),
                    Optional.empty(), true);
        }
        long every = wed ? Keepsakes.EVERY_DAYS_WED : Keepsakes.EVERY_DAYS;
        if (band.atLeast(Band.FRIEND) && (ties.keepsakeDay() < 0 || day - ties.keepsakeDay() >= every)
                && random.nextInt(wed ? 2 : 3) == 0) {
            var keepsake = Keepsakes.of(facts.job(), facts.child());
            return new Encounter(pick(random, TALK + "keepsake", KEEPSAKE, Part.number(keepsake.count()),
                    Part.of(Kind.ITEM, keepsake.item().toString())), Optional.empty(), Optional.of(keepsake), false);
        }
        if (facts.routine() == Routine.WORKING && !band.atLeast(Band.FRIEND) && topic != Topic.WORK && random.nextInt(3) == 0) {
            return new Encounter(pick(random, TALK + "busy." + temper.key(), BUSY), Optional.empty(), Optional.empty(), false, true);
        }
        if (wed && topic == Topic.FAMILY) {
            return Encounter.of(marriage.isPresent() && random.nextInt(4) != 0 ? spouse(person, marriage.get(), day)
                    : pick(random, TALK + "family.wed", FAMILY_WED));
        }
        var answer = answer(person, relation, topic, facts, open, day);
        var key = answer.line().key();
        boolean refused = key.startsWith(TALK + "curt.") || key.startsWith(TALK + "rumours.stranger.");
        return new Encounter(answer.line(), answer.asked(), Optional.empty(), false, refused);
    }

    /**
     * What {@code person} answers once pressed into it ({@link Speech}): the topic as they would tell
     * it someone they are friendly with.
     */
    public static Answer yielded(InhabitantId person, Relation relation, Topic topic, Facts facts, Optional<Favour> open, long day) {
        var told = new Relation(Math.max(relation.value(), YIELDED), relation.lastTalk(), relation.giftDay(), relation.giftsToday());
        return answer(person, told, topic, facts, open, day);
    }

    /**
     * What a talk came to: what was said, a favour asked, a keepsake given, and whether they spoke of
     * what they remember of the player (the memory is then told).
     */
    public record Encounter(Line line, Optional<Favour> asked, Optional<Keepsakes.Keepsake> keepsake, boolean recalled,
                            boolean refused) {

        public Encounter {
            Objects.requireNonNull(line, "line");
            Objects.requireNonNull(asked, "asked");
            Objects.requireNonNull(keepsake, "keepsake");
        }

        public Encounter(Line line, Optional<Favour> asked, Optional<Keepsakes.Keepsake> keepsake, boolean recalled) {
            this(line, asked, keepsake, recalled, false);
        }

        static Encounter of(Line line) {
            return new Encounter(line, Optional.empty(), Optional.empty(), false, false);
        }
    }

    /** What they say of someone else of the village: family first, then a friend or a rival, else anyone. */
    private static Line people(InhabitantId person, Facts facts, SimRandom random) {
        var tales = facts.weddings().stream().filter(told -> told.tale().isPresent()).toList();
        if (!tales.isEmpty() && random.nextInt(3) == 0) {
            // Who married whom, and how it went: the lore of the village.
            var told = tales.get(random.nextInt(tales.size()));
            return pick(random, TALK + "tale." + told.tale().orElseThrow().key(), TALE, Part.text(told.first()), Part.text(told.second()));
        }
        if (facts.others().isEmpty()) {
            return pick(random, TALK + "people.none", PEOPLE_NONE);
        }
        var bonded = new ArrayList<Line>();
        for (var other : facts.others()) {
            var name = Part.text(other.name());
            if (other.kin() != Ambient.Kin.NONE) {
                bonded.add(pick(random, TALK + "people.kin." + other.kin().name().toLowerCase(java.util.Locale.ROOT), PEOPLE_KIN, name));
                continue;
            }
            switch (Bond.between(person, other.id())) {
                case FRIENDS -> bonded.add(pick(random, TALK + "people.friend", PEOPLE_BOND, name));
                case RIVALS -> bonded.add(pick(random, TALK + "people.rival", PEOPLE_BOND, name));
                case NONE -> {
                }
            }
        }
        if (!bonded.isEmpty() && random.nextInt(4) != 0) {
            return bonded.get(random.nextInt(bonded.size()));
        }
        var anyone = facts.others().get(random.nextInt(facts.others().size()));
        return pick(random, TALK + "people.neutral", PEOPLE_NEUTRAL, Part.text(anyone.name()));
    }

    /** What {@code person} says taking a gift of {@code item} so ({@code how}) on {@code day}. */
    public static Line gift(InhabitantId person, Gift how, Optional<ResourceId> item, long day) {
        var random = draw(person, day, 300 + how.ordinal());
        return pick(random, TALK + "gift." + how.key(), how.ways,
                item.map(found -> new Part[] {Part.of(Kind.ITEM, found.toString())}).orElse(new Part[0]));
    }

    /** What {@code person} says taking part of a favour: {@code remaining} of {@code item} still to bring. */
    public static Line favourThanks(InhabitantId person, long remaining, ResourceId item, long day) {
        return pick(draw(person, day, 310), TALK + "favour.thanks", FAVOUR_THANKS, Part.number(remaining),
                Part.of(Kind.ITEM, item.toString()));
    }

    /** What {@code person} says when the favour is done. */
    public static Line favourDone(InhabitantId person, long day) {
        return pick(draw(person, day, 311), TALK + "favour.done", FAVOUR_DONE);
    }

    private static Answer said(Line line) {
        return new Answer(line, Optional.empty());
    }

    /** One of the {@code ways} of saying {@code key}. */
    static Line pick(SimRandom random, String key, int ways, Part... args) {
        return Line.of(key + "." + random.nextInt(ways), args);
    }

    private static Line news(InhabitantId person, Facts facts, long day, SimRandom random) {
        var weddings = facts.weddings().stream().filter(told -> told.recent() || told.away()).toList();
        if (!weddings.isEmpty() && random.nextInt(2) == 0) {
            // A wedding is the talk of the village: who, and what kind of wedding it was.
            return wedding(weddings.get(random.nextInt(weddings.size())), random);
        }
        var recent = facts.news().stream().filter(entry -> day - entry.day() <= NEWS_DAYS).toList();
        if (recent.isEmpty()) {
            // Nothing to tell: how they say so is theirs.
            return pick(random, TALK + "news.none." + Temper.of(person).key(), NEWS_NONE);
        }
        // The newest is the talk of the village; now and then something a little older.
        var entry = recent.get(Math.max(0, recent.size() - 1 - random.nextInt(Math.min(2, recent.size()))));
        return pick(random, TALK + "news", NEWS, new Part(Kind.CHRONICLE, entry.key(), entry.amount()));
    }

    /**
     * A wedding told as news: a couple that ran off and is not back yet, one with a player, one with
     * someone of another village (named), else by its kind.
     */
    private static Line wedding(Wedding.Told told, SimRandom random) {
        var first = Part.text(told.first());
        var second = Part.text(told.second());
        if (told.away()) {
            return pick(random, TALK + "wedding.away", WEDDING_AWAY, first, second);
        }
        if (told.outsider()) {
            return pick(random, TALK + "wedding.outsider", WEDDING_OUTSIDER, first, second);
        }
        if (!told.abroad().isEmpty()) {
            return pick(random, TALK + "wedding.abroad", WEDDING_ABROAD, first, second, Part.text(told.abroad()));
        }
        return pick(random, TALK + "wedding." + told.kind().key(), WEDDING_NEWS, first, second);
    }

    private static Line rumours(Facts facts, SimRandom random) {
        var things = new ArrayList<Line>();
        if (facts.threats() > 0) {
            things.add(pick(random, TALK + "rumours.threats", RUMOURS_THREATS, Part.number(facts.threats())));
        }
        if (facts.deaths() > 0) {
            things.add(pick(random, TALK + "rumours.deaths", RUMOURS_DEATHS, Part.number(facts.deaths())));
        }
        for (var rumour : facts.rumours()) {
            things.add(rumour.capital()
                    ? pick(random, TALK + "rumours.capital", RUMOURS_CAPITAL, Part.text(rumour.village()))
                    : pick(random, TALK + "rumours.village", RUMOURS_VILLAGE, Part.text(rumour.village()),
                            Part.number(rumour.level())));
        }
        return things.isEmpty() ? pick(random, TALK + "rumours.none", RUMOURS_NONE) : things.get(random.nextInt(things.size()));
    }

    private static Line work(Facts facts, SimRandom random) {
        if (facts.child()) {
            return pick(random, TALK + "work.child", WORK_CHILD);
        }
        if (facts.job().isEmpty()) {
            return pick(random, TALK + "work.none", WORK_NONE);
        }
        var job = facts.job().get();
        var named = Part.of(Kind.JOB, job.toString());
        if (facts.serving()) {
            // Each office has words of its own where the front end knows them; else the generic line.
            return new Line(TALK + "work.office." + job.namespace() + "." + job.path() + "." + random.nextInt(WORK_OFFICE),
                    TALK + "work.serving." + random.nextInt(WORK_SERVING), List.of(named));
        }
        var level = Part.number(facts.level());
        if (facts.level() >= MASTER && random.nextInt(3) == 0) {
            return pick(random, TALK + "work.master", WORK_MASTER, named, level);
        }
        if (facts.level() <= NOVICE && random.nextInt(3) == 0) {
            return pick(random, TALK + "work.novice", WORK_NOVICE, named, level);
        }
        return new Line(TALK + "work." + job.namespace() + "." + job.path() + "." + random.nextInt(WORK_TRADE),
                TALK + "work.generic." + random.nextInt(WORK_GENERIC), List.of(named, level));
    }

    private static Line family(Facts facts, SimRandom random) {
        if (facts.spouse().isPresent() && facts.own().isPresent() && random.nextInt(2) == 0) {
            // How they came to marry, and how it goes: their own part of the village's lore.
            var own = facts.own().get();
            var spouse = Part.text(facts.spouse().get());
            return own.tale().filter(tale -> tale != Wedding.Tale.MOURNED).isPresent()
                    ? pick(random, TALK + "family.tale." + own.tale().orElseThrow().key(), FAMILY_TALE, spouse)
                    : pick(random, TALK + "family.match." + own.kind().key(), FAMILY_MATCH, spouse);
        }
        if (facts.spouse().isPresent() && facts.children() > 0) {
            return pick(random, TALK + "family.married_children", FAMILY, Part.text(facts.spouse().get()),
                    Part.number(facts.children()));
        }
        if (facts.spouse().isPresent()) {
            return pick(random, TALK + "family.married", FAMILY, Part.text(facts.spouse().get()));
        }
        if (facts.children() > 0) {
            return pick(random, TALK + "family.children", FAMILY, Part.number(facts.children()));
        }
        if (!facts.parents().isEmpty()) {
            return pick(random, TALK + "family.parents", FAMILY_PARENTS, Part.text(String.join(" & ", facts.parents())));
        }
        return pick(random, TALK + "family.alone", FAMILY);
    }

    private static Line village(Facts facts, SimRandom random) {
        var name = Part.text(facts.village());
        if (facts.rationing()) {
            return pick(random, TALK + "village.hungry", VILLAGE_MOOD, name);
        }
        if (facts.deaths() > 0) {
            return pick(random, TALK + "village.mourning", VILLAGE_MOOD, name, Part.number(facts.deaths()));
        }
        if (facts.threats() > 0 && random.nextInt(2) == 0) {
            return pick(random, TALK + "village.afraid", VILLAGE_MOOD, name, Part.number(facts.threats()));
        }
        if (facts.wanted().isPresent() && random.nextInt(2) == 0) {
            return pick(random, TALK + "village.wants", VILLAGE_WANTS, name, Part.of(Kind.BUILDING, facts.wanted().get().toString()));
        }
        String standing = facts.prosperity() >= Mood.THRIVING_AT ? "good" : facts.prosperity() >= 40 ? "fair" : "poor";
        return pick(random, TALK + "village." + standing, VILLAGE_STANDING, name);
    }

    private static Answer favour(Facts facts, Optional<Favour> open, long day, SimRandom random) {
        var still = open.filter(favour -> !favour.stale(day) && !favour.done());
        if (still.isPresent()) {
            var favour = still.get();
            return said(pick(random, TALK + "favour.open", FAVOUR_OPEN, Part.number(favour.remaining()),
                    Part.of(Kind.ITEM, favour.item().toString())));
        }
        if (facts.need().isEmpty() || facts.child()) {
            return said(pick(random, TALK + "favour.none", FAVOUR_NONE));
        }
        var need = facts.need().get();
        var asked = new Favour(need.item(), Math.clamp(need.count(), 1, MOST_ASKED), 0, day);
        return new Answer(pick(random, TALK + "favour.ask", FAVOUR_ASK, Part.number(asked.wanted()),
                Part.of(Kind.ITEM, need.item().toString())), Optional.of(asked));
    }

    /** The draw of {@code person} on {@code day} for {@code salt}: the same for the same three. */
    static SimRandom draw(InhabitantId person, long day, long salt) {
        long who = person.value().getMostSignificantBits() * 31 + person.value().getLeastSignificantBits();
        return SimRandom.seeded(who).fork(day * 1_000_003L + salt);
    }
}
