package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.Locale;
import java.util.Objects;

/**
 * Pressing someone who would not talk (Kingdom Come's speech checks): persuading them, by how they
 * stand with the player and the player's honesty, or intimidating them, by the armour the player
 * wears and their valour. Fine clothes (gold) help either. Once a day; it may fail, and a failure
 * costs; an intimidation that works costs too, though they talk.
 */
public final class Speech {

    /** How the player presses. */
    public enum Approach {
        PERSUADE, INTIMIDATE;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** What the player looks like: the armour they wear (vanilla armour points) and whether in fine clothes. */
    public record Appearance(int armor, boolean finery) {

        public static final Appearance PLAIN = new Appearance(0, false);
    }

    /** How it went: whether they gave in, what the relation moves by, and what they say if they did not. */
    public record Outcome(boolean success, int delta, Line line) {

        public Outcome {
            Objects.requireNonNull(line, "line");
        }
    }

    static final String SPEECH = "citymustgrow.speech.";
    static final int WAYS = 2;
    /** What a failure costs, persuading and intimidating; what an intimidation that works costs. */
    static final int FAILED_PERSUASION = -2;
    static final int FAILED_INTIMIDATION = -5;
    static final int INTIMIDATED = -3;

    private Speech() {
    }

    /** The chance, 0.05 to 0.95, that {@code approach} works on {@code person}. */
    public static double chance(Approach approach, InhabitantId person, Relation relation, Conduct conduct, Appearance looks) {
        var temper = Temper.of(person);
        double chance = switch (approach) {
            case PERSUADE -> 0.35 + relation.value() / 200.0 + conduct.honesty() / 400.0 + switch (temper) {
                case CHATTY, CHEERFUL -> 0.1;
                case GRUFF -> -0.1;
                default -> 0;
            };
            case INTIMIDATE -> 0.25 + Math.min(20, looks.armor()) / 40.0 + conduct.valor() / 400.0 + switch (temper) {
                case SHY -> 0.2;
                case GRUFF -> -0.2;
                case WISE -> -0.1;
                default -> 0;
            };
        };
        return Math.clamp(chance + (looks.finery() ? 0.1 : 0), 0.05, 0.95);
    }

    /**
     * {@code player} presses {@code person} on {@code day}: refused unless they refused something
     * today and were not pressed yet today.
     */
    public static Outcome press(Approach approach, InhabitantId person, Relation relation, Ties ties, Conduct conduct,
                                Appearance looks, long day) {
        var temper = Temper.of(person);
        var random = Conversation.draw(person, day, 600 + approach.ordinal());
        if (relation.band() == Band.HOSTILE) {
            return new Outcome(false, 0, Conversation.pick(random, Conversation.TALK + "refuse", Conversation.REFUSE));
        }
        if (ties.speechDay() == day) {
            return new Outcome(false, 0, Conversation.pick(random, SPEECH + "again", WAYS));
        }
        if (ties.refused().filter(refusal -> refusal.day() == day).isEmpty()) {
            return new Outcome(false, 0, Conversation.pick(random, SPEECH + "nothing", WAYS));
        }
        boolean works = random.nextDouble() < chance(approach, person, relation, conduct, looks);
        if (works) {
            return new Outcome(true, approach == Approach.INTIMIDATE ? INTIMIDATED : 0,
                    Conversation.pick(random, SPEECH + approach.key() + ".yield." + temper.key(), WAYS));
        }
        return new Outcome(false, approach == Approach.INTIMIDATE ? FAILED_INTIMIDATION : FAILED_PERSUASION,
                Conversation.pick(random, SPEECH + approach.key() + ".fail." + temper.key(), WAYS));
    }
}
