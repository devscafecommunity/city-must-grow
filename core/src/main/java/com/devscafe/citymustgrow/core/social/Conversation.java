package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Line.Kind;
import com.devscafe.citymustgrow.core.social.Line.Part;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.InhabitantId;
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
        FAVOUR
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
     */
    public record Facts(String village, Optional<ResourceId> job, boolean serving, int level, boolean child,
                        Optional<String> spouse, int children, List<String> parents, List<Chronicle.Entry> news,
                        List<Rumour> rumours, long threats, long deaths, int prosperity, boolean rationing,
                        Optional<ResourceId> wanted, Optional<Need> need) {

        public Facts {
            Objects.requireNonNull(village, "village");
            Objects.requireNonNull(job, "job");
            Objects.requireNonNull(spouse, "spouse");
            parents = List.copyOf(parents);
            news = List.copyOf(news);
            rumours = List.copyOf(rumours);
            Objects.requireNonNull(wanted, "wanted");
            Objects.requireNonNull(need, "need");
        }
    }

    /** What they say, and a favour they now ask (only answering {@link Topic#FAVOUR}). */
    public record Answer(Line line, Optional<Favour> asked) {
    }

    /** News older than this many days is no news. */
    public static final long NEWS_DAYS = 7;
    /** A favour asks for at most this many of a thing. */
    public static final int MOST_ASKED = 32;

    static final String TALK = "citymustgrow.talk.";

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
            return said(Line.of(TALK + "refuse." + random.nextInt(3)));
        }
        boolean personal = topic == Topic.FAMILY || topic == Topic.RUMOURS || topic == Topic.FAVOUR;
        if (band == Band.WARY && personal) {
            return said(Line.of(TALK + "curt." + random.nextInt(2)));
        }
        return switch (topic) {
            case NEWS -> said(news(facts, day, random));
            case RUMOURS -> said(band.atLeast(Band.FRIENDLY) ? rumours(facts, random) : Line.of(TALK + "rumours.stranger"));
            case WORK -> said(work(facts));
            case FAMILY -> said(family(facts));
            case VILLAGE -> said(village(facts, random));
            case FAVOUR -> favour(facts, open, day);
        };
    }

    private static Answer said(Line line) {
        return new Answer(line, Optional.empty());
    }

    private static Line news(Facts facts, long day, SimRandom random) {
        var recent = facts.news().stream().filter(entry -> day - entry.day() <= NEWS_DAYS).toList();
        if (recent.isEmpty()) {
            return Line.of(TALK + "news.none." + random.nextInt(2));
        }
        // The newest is the talk of the village; now and then something a little older.
        var entry = recent.get(Math.max(0, recent.size() - 1 - random.nextInt(Math.min(2, recent.size()))));
        return Line.of(TALK + "news." + random.nextInt(3), new Part(Kind.CHRONICLE, entry.key(), entry.amount()));
    }

    private static Line rumours(Facts facts, SimRandom random) {
        var things = new ArrayList<Line>();
        if (facts.threats() > 0) {
            things.add(Line.of(TALK + "rumours.threats", Part.number(facts.threats())));
        }
        if (facts.deaths() > 0) {
            things.add(Line.of(TALK + "rumours.deaths", Part.number(facts.deaths())));
        }
        for (var rumour : facts.rumours()) {
            things.add(rumour.capital()
                    ? Line.of(TALK + "rumours.capital", Part.text(rumour.village()))
                    : Line.of(TALK + "rumours.village", Part.text(rumour.village()), Part.number(rumour.level())));
        }
        return things.isEmpty() ? Line.of(TALK + "rumours.none") : things.get(random.nextInt(things.size()));
    }

    private static Line work(Facts facts) {
        if (facts.child()) {
            return Line.of(TALK + "work.child");
        }
        if (facts.job().isEmpty()) {
            return Line.of(TALK + "work.none");
        }
        var job = facts.job().get();
        if (facts.serving()) {
            return Line.of(TALK + "work.serving", Part.of(Kind.JOB, job.toString()));
        }
        // Each trade has words of its own where the front end knows them; else the generic line.
        return new Line(TALK + "work." + job.namespace() + "." + job.path(), TALK + "work.generic",
                List.of(Part.of(Kind.JOB, job.toString()), Part.number(facts.level())));
    }

    private static Line family(Facts facts) {
        if (facts.spouse().isPresent() && facts.children() > 0) {
            return Line.of(TALK + "family.married_children", Part.text(facts.spouse().get()), Part.number(facts.children()));
        }
        if (facts.spouse().isPresent()) {
            return Line.of(TALK + "family.married", Part.text(facts.spouse().get()));
        }
        if (facts.children() > 0) {
            return Line.of(TALK + "family.children", Part.number(facts.children()));
        }
        if (!facts.parents().isEmpty()) {
            return Line.of(TALK + "family.parents", Part.text(String.join(" & ", facts.parents())));
        }
        return Line.of(TALK + "family.alone");
    }

    private static Line village(Facts facts, SimRandom random) {
        var name = Part.text(facts.village());
        if (facts.rationing()) {
            return Line.of(TALK + "village.hungry", name);
        }
        if (facts.wanted().isPresent() && random.nextInt(2) == 0) {
            return Line.of(TALK + "village.wants", name, Part.of(Kind.BUILDING, facts.wanted().get().toString()));
        }
        String mood = facts.prosperity() >= 70 ? "good" : facts.prosperity() >= 40 ? "fair" : "poor";
        return Line.of(TALK + "village." + mood, name);
    }

    private static Answer favour(Facts facts, Optional<Favour> open, long day) {
        var still = open.filter(favour -> !favour.stale(day) && !favour.done());
        if (still.isPresent()) {
            var favour = still.get();
            return said(Line.of(TALK + "favour.open", Part.number(favour.remaining()), Part.of(Kind.ITEM, favour.item().toString())));
        }
        if (facts.need().isEmpty() || facts.child()) {
            return said(Line.of(TALK + "favour.none"));
        }
        var need = facts.need().get();
        var asked = new Favour(need.item(), Math.clamp(need.count(), 1, MOST_ASKED), 0, day);
        return new Answer(Line.of(TALK + "favour.ask", Part.number(asked.wanted()), Part.of(Kind.ITEM, need.item().toString())),
                Optional.of(asked));
    }

    /** The draw of {@code person} on {@code day} for {@code salt}: the same for the same three. */
    static SimRandom draw(InhabitantId person, long day, long salt) {
        long who = person.value().getMostSignificantBits() * 31 + person.value().getLeastSignificantBits();
        return SimRandom.seeded(who).fork(day * 1_000_003L + salt);
    }
}
