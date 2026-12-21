package com.devscafe.citymustgrow.client.tavern;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.TavernAct;
import com.devscafe.citymustgrow.protocol.TavernTalk;
import com.devscafe.citymustgrow.protocol.TavernView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.network.chat.Component;

/**
 * What can be talked about with someone in a tavern, and what they answer («taberna viva»). A band's
 * man is plain: who they are and their terms. A companion has more to say: who they are, their
 * story, what they think of the others, their terms. A traveller says what the server gave them. Each
 * answer is lang lines, picked for who speaks (the same person says it the same way), and the
 * act under them: hire, ask to join, ask for a song, see the wares.
 */
public final class TavernTalkWords {

    /** The ways a greeting is said: {@code <key>.1} to {@code <key>.WAYS}. */
    static final int WAYS = 3;

    /** What may be asked. */
    public enum Topic {
        WHO, STORY, OTHERS, TERMS, NEWS;

        public String key() {
            return "citymustgrow.tavern.talk.topic." + name().toLowerCase(Locale.ROOT);
        }
    }

    private TavernTalkWords() {
    }

    /** The topics one may ask {@code talk}'s subject about, the first one the opening. */
    public static List<Topic> topics(TavernTalk talk) {
        return switch (talk.subject()) {
            case BAND -> List.of(Topic.WHO, Topic.TERMS);
            case COMPANION -> List.of(Topic.WHO, Topic.STORY, Topic.OTHERS, Topic.TERMS);
            case BARD, BOOKSELLER, MERCHANT -> List.of(Topic.NEWS);
        };
    }

    /** What {@code talk}'s subject answers about {@code topic}. */
    public static List<Component> answer(TavernTalk talk, Topic topic) {
        return switch (talk.subject()) {
            case BAND -> talk.band().map(band -> band(talk, band, topic)).orElse(List.of(gone()));
            case COMPANION -> talk.hero().map(hero -> companion(hero, topic)).orElse(List.of(gone()));
            case BARD, BOOKSELLER, MERCHANT -> talk.said().stream()
                    .<Component>map(line -> Component.translatable(line.key(), line.args().toArray())).toList();
        };
    }

    private static Component gone() {
        return Component.translatable(TavernWords.key(TavernView.Verdict.GONE));
    }

    private static List<Component> band(TavernTalk talk, TavernView.Band band, Topic topic) {
        var troop = VillageNames.job(band.troop());
        if (topic == Topic.TERMS) {
            var lines = new ArrayList<Component>();
            lines.add(Component.translatable("citymustgrow.tavern.talk.band.terms", band.count(), troop, band.price(), band.wage()));
            verdict(band.verdict()).ifPresent(lines::add);
            return lines;
        }
        return List.of(Component.translatable(way("citymustgrow.tavern.talk.band.who", talk.face().who().hashCode()), troop,
                band.count(), band.tier()));
    }

    private static List<Component> companion(TavernView.Hero hero, Topic topic) {
        var id = hero.id();
        var lines = new ArrayList<Component>();
        switch (topic) {
            case STORY -> {
                for (int line = 1; line <= hero.story(); line++) {
                    lines.add(Component.translatable("citymustgrow.companion." + id + ".story." + line));
                }
            }
            case OTHERS -> {
                lines.add(Component.translatable("citymustgrow.tavern.talk.companion.ways", TavernWords.ways(hero)));
                lines.add(hero.likes().isEmpty() ? Component.translatable("citymustgrow.tavern.talk.companion.likes_none")
                        : Component.translatable("citymustgrow.tavern.talk.companion.likes", String.join(", ", hero.likes())));
                if (!hero.dislikes().isEmpty()) {
                    lines.add(Component.translatable("citymustgrow.tavern.talk.companion.dislikes", String.join(", ", hero.dislikes())));
                }
            }
            case TERMS -> {
                lines.add(Component.translatable("citymustgrow.tavern.talk.companion.terms", hero.price(), hero.wage(), hero.minLevel()));
                lines.add(TavernWords.skills(hero.skills()));
                verdict(hero.verdict()).ifPresent(lines::add);
            }
            default -> {
                lines.add(Component.translatable(way("citymustgrow.tavern.talk.companion.who", id.hashCode()), hero.name()));
                lines.add(Component.translatable("citymustgrow.companion." + id + ".origin"));
            }
        }
        return lines;
    }

    private static Optional<Component> verdict(TavernView.Verdict verdict) {
        return verdict == TavernView.Verdict.OK ? Optional.empty() : Optional.of(TavernWords.why(verdict));
    }

    /** One of the {@link #WAYS} ways of saying {@code key}, the same for the same speaker. */
    static String way(String key, int speaker) {
        return key + "." + (Math.floorMod(speaker, WAYS) + 1);
    }

    /** The act under the talk: its label key. */
    public static String actKey(TavernTalk talk) {
        return "citymustgrow.tavern.talk.act." + talk.subject().name().toLowerCase(Locale.ROOT);
    }

    /** The act under the talk, if it may be done now: what is asked of the server. */
    public static Optional<TavernAct> act(TavernTalk talk) {
        var tavern = talk.tavern().tavern();
        return switch (talk.subject()) {
            case BAND -> talk.band().filter(band -> band.verdict() == TavernView.Verdict.OK)
                    .map(band -> TavernAct.hire(tavern, band.index()));
            case COMPANION -> talk.hero().filter(hero -> hero.verdict() == TavernView.Verdict.OK)
                    .map(hero -> TavernAct.recruit(tavern, hero.id()));
            case BARD -> Optional.of(TavernAct.listen(tavern, talk.id()));
            case BOOKSELLER, MERCHANT -> Optional.of(TavernAct.trade(tavern, talk.id()));
        };
    }

    /** Why the act may not be done now, if it may not. */
    public static Optional<TavernView.Verdict> refused(TavernTalk talk) {
        var verdict = switch (talk.subject()) {
            case BAND -> talk.band().map(TavernView.Band::verdict).orElse(TavernView.Verdict.GONE);
            case COMPANION -> talk.hero().map(TavernView.Hero::verdict).orElse(TavernView.Verdict.GONE);
            case BARD, BOOKSELLER, MERCHANT -> TavernView.Verdict.OK;
        };
        return verdict == TavernView.Verdict.OK ? Optional.empty() : Optional.of(verdict);
    }

    /** The price on the act's button, if it has one. */
    public static Optional<Integer> price(TavernTalk talk) {
        return switch (talk.subject()) {
            case BAND -> talk.band().map(TavernView.Band::price);
            case COMPANION -> talk.hero().map(TavernView.Hero::price);
            case BARD, BOOKSELLER, MERCHANT -> Optional.empty();
        };
    }

    /** Who they are, under their name on the stage. */
    public static Component what(TavernTalk talk) {
        return switch (talk.subject()) {
            case BAND -> talk.band().<Component>map(band -> Component.translatable("citymustgrow.tavern.talk.band.what", band.count()))
                    .orElse(Component.empty());
            case COMPANION -> talk.hero().map(hero -> VillageNames.job(hero.troop())).orElse(Component.empty());
            case BARD, BOOKSELLER, MERCHANT -> Component.translatable("citymustgrow.tavern.talk.visitor");
        };
    }

    /** Beside the act: why it may not be had, if it may not; the terms of a hire otherwise; nothing for a traveller. */
    public static Component status(TavernTalk talk) {
        var why = refused(talk);
        if (why.isPresent()) {
            return TavernWords.why(why.get());
        }
        return switch (talk.subject()) {
            case BAND -> talk.band().<Component>map(band -> Component.translatable("citymustgrow.tavern.talk.wage", band.wage()))
                    .orElse(Component.empty());
            case COMPANION -> talk.hero().<Component>map(hero -> Component.translatable("citymustgrow.tavern.talk.wage", hero.wage()))
                    .orElse(Component.empty());
            case BARD, BOOKSELLER, MERCHANT -> Component.empty();
        };
    }

    /** Their name. */
    public static Component name(TavernTalk talk) {
        return switch (talk.subject()) {
            case BAND -> talk.band().map(band -> VillageNames.job(band.troop())).orElse(Component.literal(talk.name()));
            case COMPANION -> Component.literal(talk.hero().map(TavernView.Hero::name).orElse(talk.name()));
            case BARD, BOOKSELLER, MERCHANT -> Component.translatable(talk.name());
        };
    }
}
