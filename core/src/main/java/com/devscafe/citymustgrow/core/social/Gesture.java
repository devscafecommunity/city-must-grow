package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.Locale;
import java.util.Objects;

/**
 * Something a player does for one of a village's people besides talking and giving: a compliment,
 * a joke, a tease, a word of comfort. How it is taken is theirs ({@link Temper}), and the hour's
 * (the village's {@link Mood}; how well they know the player): a gruff one has no time for jokes, a
 * shy one blushes at a compliment, and nobody laughs while the village mourns. One gesture a day
 * counts; the rest are shrugged off.
 */
public enum Gesture {
    COMPLIMENT,
    JOKE,
    TEASE,
    COMFORT;

    static final String ACT = "citymustgrow.act.";
    /** How many ways each reaction is said. */
    static final int WAYS = 2;
    static final int WARY = 3;
    static final int NOT_NOW = 3;
    static final int STRANGER = 3;
    static final int NOTHING = 2;

    /** What they say, how much the relation moves, and whether the gesture counted (the first of the day). */
    public record Reaction(Line line, int delta, boolean counted) {

        public Reaction {
            Objects.requireNonNull(line, "line");
        }
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * How {@code person}, standing so with the player ({@code relation}, {@code ties}), takes this
     * gesture on {@code day} while {@code mood} weighs on the village.
     */
    public Reaction taken(InhabitantId person, Relation relation, Ties ties, Mood mood, long day) {
        var random = Conversation.draw(person, day, 400 + ordinal());
        var band = relation.band();
        var temper = Temper.of(person);
        if (band == Band.HOSTILE) {
            return new Reaction(Conversation.pick(random, Conversation.TALK + "refuse", Conversation.REFUSE), 0, false);
        }
        if (ties.gestureDay() == day) {
            return new Reaction(Line.of(ACT + "again." + temper.key()), 0, false);
        }
        if (band == Band.WARY) {
            return counted(pick(random, "wary", WARY), 0);
        }
        return switch (this) {
            case COMPLIMENT -> counted(pick(random, "compliment." + temper.key(), WAYS), switch (temper) {
                case CHEERFUL, CHATTY -> 3;
                case GRUFF -> 1;
                case SHY -> 4;
                case WISE -> 2;
            });
            case JOKE -> mood.troubled() ? counted(pick(random, "joke.not_now", NOT_NOW), -3)
                    : counted(pick(random, "joke." + temper.key(), WAYS), switch (temper) {
                        case CHEERFUL -> 4;
                        case CHATTY -> 3;
                        case SHY, WISE -> 1;
                        case GRUFF -> -3;
                    });
            // Only friends tease and are teased.
            case TEASE -> !band.atLeast(Band.FRIEND) ? counted(pick(random, "tease.stranger", STRANGER), -4)
                    : counted(pick(random, "tease." + temper.key(), WAYS), switch (temper) {
                        case CHEERFUL -> 3;
                        case GRUFF, CHATTY -> 2;
                        case WISE -> 1;
                        case SHY -> -3;
                    });
            case COMFORT -> !mood.troubled() ? counted(pick(random, "comfort.nothing", NOTHING), 0)
                    : counted(pick(random, "comfort." + temper.key(), WAYS), switch (temper) {
                        case GRUFF -> 3;
                        case WISE -> 4;
                        default -> 5;
                    });
        };
    }

    private static Line pick(SimRandom random, String key, int ways) {
        return Conversation.pick(random, ACT + key, ways);
    }

    private static Reaction counted(Line line, int delta) {
        return new Reaction(line, delta, true);
    }
}
