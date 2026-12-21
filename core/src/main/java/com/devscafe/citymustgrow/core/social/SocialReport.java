package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Wedding;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The social life of a village put in words for an operator ({@code /citymustgrow debug social}):
 * who a person is to the social rules (temper, tastes, bonds), how they stand with a player and what
 * they keep of them; a player's conduct and heart; a village's mood, weddings and the word going
 * round. Pure: the command gathers what it shows.
 */
public final class SocialReport {

    /** How many of a village's relations are shown, the warmest and the coldest. */
    public static final int SHOWN = 3;

    private SocialReport() {
    }

    /** One person of the village and what the social rules make of them. */
    public record Person(Inhabitant inhabitant, Optional<ResourceId> profession) {
    }

    /** What a person is like and who they are close to or at odds with among {@code others}. */
    public static List<String> person(Person person, List<Inhabitant> others) {
        var id = person.inhabitant().id();
        var tastes = Tastes.of(id, person.profession());
        var lines = new ArrayList<String>();
        lines.add(person.inhabitant().fullName() + " (" + Temper.of(id).key() + person.profession().map(trade -> ", " + trade.path())
                .orElse("") + "): loves " + key(tastes.loved()) + ", likes " + key(tastes.liked()) + ", dislikes "
                + key(tastes.disliked()));
        lines.add("friends: " + named(others, id, Bond.FRIENDS) + "; rivals: " + named(others, id, Bond.RIVALS));
        return lines;
    }

    /**
     * How {@code person} stands with a player whose conduct is {@code conduct}, on {@code day}: the
     * relation, what a stranger would make of them, the favour asked and what else is kept.
     */
    public static List<String> with(InhabitantId person, Relation relation, Optional<Favour> favour, Ties ties, Conduct conduct,
                                    long day) {
        var lines = new ArrayList<String>();
        var temper = Temper.of(person);
        lines.add("relation " + signed(relation.value()) + " (" + relation.band().key() + "), last talk "
                + dayOf(relation.lastTalk()) + ", gifts today " + (relation.giftDay() == day ? relation.giftsToday() : 0)
                + "; first impression " + signed(conduct.firstImpression(temper)) + " (regard " + signed(conduct.regard(temper))
                + ")");
        lines.add(favour.map(asked -> "favour: " + asked.brought() + "/" + asked.wanted() + " " + asked.item()
                        + " asked on day " + asked.asked() + (asked.stale(day) ? " (stale)" : ""))
                .orElse("favour: none"));
        lines.add("memory: " + ties.memory().map(memory -> memory.kind().key() + " on day " + memory.day()
                + memory.item().map(item -> " (" + item + ")").orElse("") + (memory.told() ? ", told" : "")).orElse("none")
                + "; refused: " + ties.refused().map(refusal -> refusal.topic().name().toLowerCase(Locale.ROOT) + " on day "
                + refusal.day()).orElse("nothing") + "; courting closed " + (ties.courtClosedUntil() > day
                ? "until day " + ties.courtClosedUntil() : "no"));
        return lines;
    }

    /** A player's conduct, what the villages call it, and their heart; {@code names} names the people. */
    public static List<String> player(String name, Conduct conduct, Courtship.Heart heart, Function<InhabitantId, String> names) {
        var lines = new ArrayList<String>();
        var traits = conduct.traits().stream().map(Conduct.Trait::key).collect(Collectors.joining(", "));
        lines.add(name + ": generosity " + signed(conduct.generosity()) + ", honesty " + signed(conduct.honesty()) + ", mercy "
                + signed(conduct.mercy()) + ", valor " + signed(conduct.valor()) + "; fame " + signed(conduct.fame())
                + "; traits: " + (traits.isEmpty() ? "none" : traits));
        lines.add(heart.married().map(marriage -> "married to " + names.apply(marriage.spouse()) + " ("
                        + marriage.kind().key() + ") since day " + marriage.since() + (marriage.widowed() ? ", widowed" : ""))
                .or(() -> heart.courting().map(courtship -> "courting " + names.apply(courtship.person()) + ": "
                        + courtship.progress() + "/" + Courtship.RIPE + " since day " + courtship.since() + ", last scene "
                        + dayOf(courtship.lastScene())))
                .orElse("heart: free"));
        return lines;
    }

    /**
     * A village's social state: its mood, its weddings (the last {@code SHOWN}), the word going round,
     * and of its relations with players the warmest and the coldest.
     */
    public static List<String> village(String name, Mood mood, List<Wedding> weddings, List<Acquaintances.Word> words,
                                       List<Acquaintances.Entry> relations, long day, Function<InhabitantId, String> names,
                                       Function<UUID, String> players) {
        var lines = new ArrayList<String>();
        lines.add(name + ": mood " + mood.key() + ", " + relations.size() + " relations with players, " + words.size()
                + " words going round, " + weddings.size() + " weddings");
        weddings.stream().skip(Math.max(0, weddings.size() - SHOWN)).forEach(wedding -> lines.add("  wedding: "
                + wedding.firstName() + " & " + wedding.secondName() + " (" + wedding.kind().key() + ", day " + wedding.day()
                + (wedding.abroad().isEmpty() ? "" : ", in " + wedding.abroad()) + ") harmony " + signed(wedding.harmony(day))
                + (wedding.lasting() ? "" : ", ended day " + wedding.ended())));
        words.forEach(word -> lines.add("  word: " + names.apply(word.person()) + " saw " + players.apply(word.player()) + " "
                + word.deed().name().toLowerCase(Locale.ROOT) + " on day " + word.day() + ", " + word.knew().size() + " know"));
        var warmest = relations.stream().sorted(Comparator.comparingInt((Acquaintances.Entry entry) -> entry.relation().value())
                .reversed()).limit(SHOWN).toList();
        var coldest = relations.stream().sorted(Comparator.comparingInt(entry -> entry.relation().value())).limit(SHOWN)
                .filter(entry -> !warmest.contains(entry)).toList();
        warmest.forEach(entry -> lines.add("  warmest: " + relation(entry, names, players)));
        coldest.forEach(entry -> lines.add("  coldest: " + relation(entry, names, players)));
        return lines;
    }

    private static String relation(Acquaintances.Entry entry, Function<InhabitantId, String> names, Function<UUID, String> players) {
        return names.apply(entry.person()) + " with " + players.apply(entry.player()) + " " + signed(entry.relation().value())
                + " (" + entry.relation().band().key() + ")";
    }

    private static String named(List<Inhabitant> others, InhabitantId id, Bond bond) {
        var named = others.stream().filter(other -> !other.id().equals(id) && Bond.between(id, other.id()) == bond)
                .map(Inhabitant::fullName).collect(Collectors.joining(", "));
        return named.isEmpty() ? "none" : named;
    }

    private static String key(Tastes.Kind kind) {
        return kind.name().toLowerCase(Locale.ROOT);
    }

    private static String dayOf(long day) {
        return day < 0 ? "never" : "day " + day;
    }

    private static String signed(int value) {
        return value > 0 ? "+" + value : Integer.toString(value);
    }
}
