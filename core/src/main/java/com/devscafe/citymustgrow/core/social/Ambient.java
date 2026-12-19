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
 * The village's life the player only passes by (decision conversas-e-relacoes): a greeting from
 * someone they walk past, and a few words overheard between two of its people, one saying and the
 * other answering. What they say follows from who they are ({@link Temper}), what weighs on the
 * village ({@link Mood}), what they are to each other and what they think of the player.
 */
public final class Ambient {

    /** The parts of the day a greeting knows. */
    public enum Time {
        MORNING, DAY, EVENING, NIGHT;

        /** The part of the day at {@code dayTime} (ticks into the day, 0 at sunrise). */
        public static Time of(long dayTime) {
            long tick = Math.floorMod(dayTime, 24_000L);
            if (tick < 5_000) {
                return MORNING;
            }
            if (tick < 11_000) {
                return DAY;
            }
            return tick < 13_500 ? EVENING : NIGHT;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** What the listener of an overheard talk is to the speaker. */
    public enum Kin {
        NONE,
        /** They are married. */
        SPOUSES,
        /** The speaker is the listener's parent. */
        PARENT,
        /** The speaker is the listener's child. */
        CHILD,
        /** They share a parent. */
        SIBLINGS
    }

    /** One of the two who talk: who they are, their name, their trade or office if any. */
    public record Voice(InhabitantId id, String name, Optional<ResourceId> job) {

        public Voice {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(job, "job");
        }
    }

    /**
     * Two of the village's people talking where a player hears them.
     *
     * @param speaker  who speaks first
     * @param listener who answers
     * @param kin      what the listener is to the speaker
     * @param band     how the speaker stands with the player who hears them
     * @param player   the player's name
     * @param news     the village's chronicle, oldest first
     * @param mood     what weighs on the village
     * @param wanted   what the village wants built next, if anything
     * @param time     the part of the day
     * @param day      the village's day
     * @param moment   which talk of the day this is: talks a moment apart are not the same talk
     * @param third    someone else the speaker has on their mind, if anyone
     * @param wedding  a marriage the village talks of (news, or a tale of an older one), if any
     */
    public record Scene(Voice speaker, Voice listener, Kin kin, Band band, String player, List<Chronicle.Entry> news, Mood mood,
                        Optional<ResourceId> wanted, Time time, long day, long moment, Optional<Third> third,
                        Optional<Wedding.Told> wedding) {

        /** A scene with no marriage to talk of. */
        public Scene(Voice speaker, Voice listener, Kin kin, Band band, String player, List<Chronicle.Entry> news, Mood mood,
                     Optional<ResourceId> wanted, Time time, long day, long moment, Optional<Third> third) {
            this(speaker, listener, kin, band, player, news, mood, wanted, time, day, moment, third, Optional.empty());
        }

        /** A scene with nobody else on the speaker's mind. */
        public Scene(Voice speaker, Voice listener, Kin kin, Band band, String player, List<Chronicle.Entry> news, Mood mood,
                     Optional<ResourceId> wanted, Time time, long day, long moment) {
            this(speaker, listener, kin, band, player, news, mood, wanted, time, day, moment, Optional.empty());
        }

        /** How the two get on, kin aside. */
        public Bond bond() {
            return kin == Kin.NONE ? Bond.between(speaker.id(), listener.id()) : Bond.NONE;
        }

        public Scene {
            Objects.requireNonNull(speaker, "speaker");
            Objects.requireNonNull(listener, "listener");
            Objects.requireNonNull(kin, "kin");
            Objects.requireNonNull(band, "band");
            Objects.requireNonNull(player, "player");
            news = List.copyOf(news);
            Objects.requireNonNull(mood, "mood");
            Objects.requireNonNull(wanted, "wanted");
            Objects.requireNonNull(time, "time");
            Objects.requireNonNull(third, "third");
            Objects.requireNonNull(wedding, "wedding");
        }
    }

    /** Someone else the speaker has on their mind: a friend or a rival of theirs. */
    public record Third(String name, Bond bond) {

        public Third {
            Objects.requireNonNull(name, "name");
            if (bond == Bond.NONE) {
                throw new IllegalArgumentException("a friend or a rival");
            }
        }
    }

    /**
     * What a player overhears, the saying and its answer, and what the listener now thinks of the
     * player for it ({@code hearsay}: +1 heard well of, −1 ill, 0 nothing; word of mouth).
     */
    public record Exchange(List<Line> lines, int hearsay) {

        public Exchange {
            lines = List.copyOf(lines);
        }
    }

    /** A person greets the same player at most this often (ticks): half a day. */
    public static final long GREET_TICKS = 12_000;
    /** A player overhears a conversation at most this often (ticks). */
    public static final long OVERHEAR_TICKS = 1_200;

    static final String GREET = "citymustgrow.greet.";
    static final String GOSSIP = "citymustgrow.gossip.";

    /** How many ways each greeting can be said (see {@link Conversation#pick}). */
    static final int GREET_HOSTILE = 4;
    static final int GREET_WARY = 4;
    static final int GREET_FRIEND = 2;
    static final int GREET_MOOD = 2;
    static final int GREET_SPOUSE = 2;
    /** A spouse whose marriage is unhappy greets the player coolly, in this many ways. */
    static final int GREET_SPOUSE_COLD = 3;

    /** What can be talked about overheard, and in how many ways (each a saying and its answer). */
    enum Subject {
        NEWS("news", 4),
        PLAYER_GOOD("player.good", 3),
        PLAYER_BAD("player.bad", 3),
        SPOUSES("kin.spouses", 5),
        PARENT("kin.parent", 3),
        CHILD("kin.child", 3),
        SIBLINGS("kin.siblings", 2),
        HUNGRY("mood.hungry", 3),
        AFRAID("mood.afraid", 3),
        MOURNING("mood.mourning", 2),
        THRIVING("mood.thriving", 2),
        WANTED("wanted", 3),
        WORK("work", 3),
        TIME("time", 3),
        TEMPER("temper", 4),
        FRIENDS("bond.friends", 3),
        RIVALS("bond.rivals", 3),
        ABOUT_FRIEND("about.friend", 3),
        ABOUT_RIVAL("about.rival", 3),
        /** A wedding that is news, by its kind (or a couple still away, or one married to another village). */
        WEDDING("wedding", 2),
        /** A tale of an older marriage. */
        TALE("tale", 2);

        final String key;
        final int ways;

        Subject(String key, int ways) {
            this.key = key;
            this.ways = ways;
        }
    }

    private Ambient() {
    }

    /**
     * What {@code person}, standing so with the player ({@code band}), says passing them by at
     * {@code time}, while {@code mood} weighs on the village.
     */
    public static Line greeting(InhabitantId person, Band band, Time time, Mood mood, String player, long day) {
        var random = Conversation.draw(person, day, 101);
        return switch (band) {
            case HOSTILE -> Conversation.pick(random, GREET + "hostile", GREET_HOSTILE);
            case WARY -> Conversation.pick(random, GREET + "wary", GREET_WARY);
            case NEUTRAL, FRIENDLY -> mood.troubled() && random.nextInt(3) == 0
                    ? Conversation.pick(random, GREET + "mood." + mood.key(), GREET_MOOD)
                    : Line.of(GREET + Temper.of(person).key() + "." + time.key());
            case FRIEND, CONFIDANT -> mood.troubled() && random.nextInt(3) == 0
                    ? Conversation.pick(random, GREET + "mood." + mood.key(), GREET_MOOD)
                    : Conversation.pick(random, GREET + "friend." + time.key(), GREET_FRIEND, Part.text(player));
        };
    }

    /** What the player's spouse says passing them by at {@code time}. */
    public static Line spouseGreeting(InhabitantId person, Time time, String player, long day) {
        return Conversation.pick(Conversation.draw(person, day, 102), GREET + "spouse." + time.key(), GREET_SPOUSE, Part.text(player));
    }

    /**
     * As {@link #spouseGreeting(InhabitantId, Time, String, long)}, the marriage faring {@code fate}: an
     * unhappy spouse greets the player coolly now and then (§8.8).
     */
    public static Line spouseGreeting(InhabitantId person, Time time, String player, long day, Wedding.Fate fate) {
        var random = Conversation.draw(person, day, 103);
        if (fate == Wedding.Fate.UNHAPPY && random.nextInt(2) == 0) {
            return Conversation.pick(random, GREET + "spouse.cold", GREET_SPOUSE_COLD, Part.text(player));
        }
        return spouseGreeting(person, time, player, day);
    }

    /**
     * What a player overhears: the speaker says something and the listener answers, as two lines
     * (the speaker's, then the listener's). The same scene says the same.
     */
    public static Exchange exchange(Scene scene) {
        var random = Conversation.draw(scene.speaker().id(), scene.day(), 202 + 7 * scene.moment());
        var subject = subject(scene, random);
        int which = random.nextInt(subject.ways);
        String key = GOSSIP + switch (subject) {
            case TIME -> "time." + scene.time().key();
            case TEMPER -> "temper." + Temper.of(scene.speaker().id()).key();
            case WEDDING -> "wedding." + weddingKey(scene.wedding().orElseThrow());
            case TALE -> "tale." + scene.wedding().flatMap(Wedding.Told::tale).orElseThrow().key();
            default -> subject.key;
        } + "." + which;
        var extra = extra(scene, subject);
        var said = new ArrayList<Part>(List.of(Part.text(scene.speaker().name()), Part.text(scene.listener().name())));
        var answered = new ArrayList<Part>(List.of(Part.text(scene.listener().name()), Part.text(scene.speaker().name())));
        said.addAll(extra);
        answered.addAll(extra);
        int hearsay = subject == Subject.PLAYER_GOOD ? 1 : subject == Subject.PLAYER_BAD ? -1 : 0;
        return new Exchange(List.of(new Line(key + ".a", "", said), new Line(key + ".b", "", answered)), hearsay);
    }

    /** The pool a wedding that is news is talked of in: run off and away, with a player, with another village, else its kind. */
    private static String weddingKey(Wedding.Told told) {
        if (told.away()) {
            return "away";
        }
        if (told.outsider()) {
            return "outsider";
        }
        return told.abroad().isEmpty() ? told.kind().key() : "abroad";
    }

    /** What the two talk about: drawn among what there is to say, the weightier more often. */
    private static Subject subject(Scene scene, SimRandom random) {
        var weighed = new ArrayList<Subject>();
        if (latest(scene).isPresent()) {
            add(weighed, Subject.NEWS, 2);
        }
        if (scene.band().atLeast(Band.FRIEND)) {
            add(weighed, Subject.PLAYER_GOOD, 2);
        } else if (!scene.band().atLeast(Band.NEUTRAL)) {
            add(weighed, Subject.PLAYER_BAD, 3);
        }
        switch (scene.kin()) {
            case SPOUSES -> add(weighed, Subject.SPOUSES, 3);
            case PARENT -> add(weighed, Subject.PARENT, 3);
            case CHILD -> add(weighed, Subject.CHILD, 3);
            case SIBLINGS -> add(weighed, Subject.SIBLINGS, 2);
            case NONE -> {
            }
        }
        switch (scene.mood()) {
            case HUNGRY -> add(weighed, Subject.HUNGRY, 3);
            case AFRAID -> add(weighed, Subject.AFRAID, 3);
            case MOURNING -> add(weighed, Subject.MOURNING, 3);
            case THRIVING -> add(weighed, Subject.THRIVING, 1);
            case CALM -> {
            }
        }
        switch (scene.bond()) {
            case FRIENDS -> add(weighed, Subject.FRIENDS, 2);
            case RIVALS -> add(weighed, Subject.RIVALS, 3);
            case NONE -> {
            }
        }
        scene.third().ifPresent(third -> add(weighed, third.bond() == Bond.FRIENDS ? Subject.ABOUT_FRIEND : Subject.ABOUT_RIVAL, 2));
        scene.wedding().ifPresent(told -> {
            if (told.recent() || told.away()) {
                add(weighed, Subject.WEDDING, 3);
            } else if (told.tale().isPresent()) {
                add(weighed, Subject.TALE, 2);
            }
        });
        if (scene.wanted().isPresent()) {
            add(weighed, Subject.WANTED, 1);
        }
        if (scene.speaker().job().isPresent()) {
            add(weighed, Subject.WORK, 1);
        }
        add(weighed, Subject.TIME, 1);
        add(weighed, Subject.TEMPER, 2);
        return weighed.get(random.nextInt(weighed.size()));
    }

    private static void add(List<Subject> weighed, Subject subject, int weight) {
        for (int i = 0; i < weight; i++) {
            weighed.add(subject);
        }
    }

    /** What goes into the talk besides the two names. */
    private static List<Part> extra(Scene scene, Subject subject) {
        return switch (subject) {
            case NEWS -> latest(scene).map(entry -> new Part(Kind.CHRONICLE, entry.key(), entry.amount())).stream().toList();
            case PLAYER_GOOD, PLAYER_BAD -> List.of(Part.text(scene.player()));
            case WANTED -> scene.wanted().map(building -> Part.of(Kind.BUILDING, building.toString())).stream().toList();
            case WORK -> scene.speaker().job().map(job -> Part.of(Kind.JOB, job.toString())).stream().toList();
            case ABOUT_FRIEND, ABOUT_RIVAL -> scene.third().map(third -> Part.text(third.name())).stream().toList();
            case WEDDING -> scene.wedding().map(told -> told.away() || told.outsider() || told.abroad().isEmpty()
                    ? List.of(Part.text(told.first()), Part.text(told.second()))
                    : List.of(Part.text(told.first()), Part.text(told.second()), Part.text(told.abroad()))).orElse(List.of());
            case TALE -> scene.wedding().map(told -> List.of(Part.text(told.first()), Part.text(told.second()))).orElse(List.of());
            default -> List.of();
        };
    }

    private static Optional<Chronicle.Entry> latest(Scene scene) {
        return scene.news().stream().filter(entry -> scene.day() - entry.day() <= Conversation.NEWS_DAYS)
                .reduce((first, second) -> second);
    }
}
