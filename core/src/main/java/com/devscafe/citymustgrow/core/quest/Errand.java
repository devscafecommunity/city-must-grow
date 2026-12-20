package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * One kind of errand (decision missoes §11): a mission born of a {@link Lead} the world round a
 * village holds, with one deed to do out there ({@link #objective}), and then settled with whoever
 * asked. What differs between the kinds is all here: the problem it reads, who asks, what it asks,
 * the words that go into its lines, and how it may end; the {@link ErrandSource} makes the offer and
 * the plan of it the same way for every kind. Its words are {@code citymustgrow.quest.<id>.*}.
 */
public interface Errand {

    /** Its name: the source's id, the key of its words, the mark on the map. */
    String id();

    /** The problem of the village it is about, if it has one: what makes the offer. */
    Optional<Draft> draft(QuestContext context, SimRandom random);

    /** Who would ask for it first; anyone grown asks when nobody of these lives there. */
    default Predicate<Inhabitant> asks() {
        return person -> true;
    }

    /** The days it gives to be done. */
    int days(QuestOffer offer);

    /** What the player is to do out there. */
    Objective objective(QuestOffer offer);

    /** What goes into its lines (the pitch, the hint, what is said once done), after the giver's name. */
    List<Line.Part> words(QuestOffer offer);

    /** How it may end, settled with the giver. */
    List<Ending> endings(QuestOffer offer);

    /** What the player is handed when they take it. */
    default List<Effect> given(QuestOffer offer) {
        return List.of();
    }

    /**
     * The problem an errand is about: {@code key} names it (one mission of it at a time, across the
     * world), the {@code places} it sends the player to, and the twist drawn for it.
     */
    record Draft(String key, Map<String, Place> places, String twist) {
        public Draft {
            Objects.requireNonNull(key, "key");
            places = Map.copyOf(places);
            Objects.requireNonNull(twist, "twist");
        }
    }

    /** One way it may end: {@code citymustgrow.quest.<id>.choice.<key>}, and what it does. */
    record Ending(String key, List<Effect> effects) {
        public Ending {
            Objects.requireNonNull(key, "key");
            effects = List.copyOf(effects);
        }
    }
}
