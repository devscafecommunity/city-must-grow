package com.devscafe.citymustgrow.core.quest;

import java.util.Objects;
import java.util.Optional;

/**
 * What a step of a mission asks of the player (decision missoes §11). The first missions only asked
 * to hear people out ({@link Talk}); the errands also ask to bring goods to someone ({@link Bring}),
 * to get to a place ({@link Reach}), to carry a letter there ({@link Deliver}), to kill foes round a
 * place ({@link Slay}) and to clear a bandits' hideout ({@link Clear}). Each says whether talking to
 * the step's person does it, where it sends the player, and how far a {@link Deed} gets it: the log
 * adds that up ({@link Quest#tally}) until it reaches {@link #needed()}.
 */
public sealed interface Objective {

    /** How many it takes. */
    default int needed() {
        return 1;
    }

    /** Whether it is done by talking to the step's person (the server checks what {@link Bring} asks first). */
    default boolean byTalk() {
        return false;
    }

    /** The name of the place (in the mission's places) it sends the player to; empty for a person. */
    default Optional<String> goesTo() {
        return Optional.empty();
    }

    /** How far {@code deed} gets it in {@code quest}: none for a deed of another sort, or elsewhere. */
    default int credit(Deed deed, Quest quest) {
        return 0;
    }

    /** Hear the step's person out. */
    record Talk() implements Objective {

        @Override
        public boolean byTalk() {
            return true;
        }
    }

    /** Hand {@code count} of the item {@code item} ({@code minecraft:bread}) to the step's person. */
    record Bring(String item, int count) implements Objective {

        public Bring {
            Objects.requireNonNull(item, "item");
            if (count <= 0) {
                throw new IllegalArgumentException("nothing to bring: " + count);
            }
        }

        @Override
        public boolean byTalk() {
            return true;
        }
    }

    /** Get within {@code radius} blocks of the place named {@code place}. */
    record Reach(String place, int radius) implements Objective {

        public Reach {
            Objects.requireNonNull(place, "place");
        }

        @Override
        public Optional<String> goesTo() {
            return Optional.of(place);
        }

        @Override
        public int credit(Deed deed, Quest quest) {
            return deed instanceof Deed.Arrived arrived && near(quest, place, arrived.at(), radius) ? 1 : 0;
        }
    }

    /** Get within {@code radius} blocks of the place named {@code place} carrying the mission's letter. */
    record Deliver(String place, int radius) implements Objective {

        public Deliver {
            Objects.requireNonNull(place, "place");
        }

        @Override
        public Optional<String> goesTo() {
            return Optional.of(place);
        }

        @Override
        public int credit(Deed deed, Quest quest) {
            return deed instanceof Deed.Arrived arrived && arrived.letters().contains(quest.id())
                    && near(quest, place, arrived.at(), radius) ? 1 : 0;
        }
    }

    /** Kill {@code count} foes of the kind {@code foe} within {@code radius} blocks of the place named {@code place}. */
    record Slay(String foe, int count, String place, int radius) implements Objective {

        /** Any monster. */
        public static final String MONSTER = "monster";
        /** An outlaw of the bandits' bands. */
        public static final String BANDIT = "citymustgrow:bandit";

        public Slay {
            Objects.requireNonNull(foe, "foe");
            Objects.requireNonNull(place, "place");
            if (count <= 0) {
                throw new IllegalArgumentException("nobody to kill: " + count);
            }
        }

        @Override
        public int needed() {
            return count;
        }

        @Override
        public Optional<String> goesTo() {
            return Optional.of(place);
        }

        @Override
        public int credit(Deed deed, Quest quest) {
            return deed instanceof Deed.Slain slain && slain.kinds().contains(foe) && near(quest, place, slain.at(), radius) ? 1 : 0;
        }
    }

    /** Clear the bandits' hideout on the site named {@code place}: its chief killed. */
    record Clear(String place) implements Objective {

        public Clear {
            Objects.requireNonNull(place, "place");
        }

        @Override
        public Optional<String> goesTo() {
            return Optional.of(place);
        }

        @Override
        public int credit(Deed deed, Quest quest) {
            var site = quest.places().get(place);
            return deed instanceof Deed.Cleared cleared && site != null && site.near(cleared.site(), 0) ? 1 : 0;
        }
    }

    private static boolean near(Quest quest, String place, com.devscafe.citymustgrow.core.village.Position where, int radius) {
        var found = quest.places().get(place);
        return found != null && found.near(where, radius);
    }
}
