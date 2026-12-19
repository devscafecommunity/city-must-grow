package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a source reads of a village to propose missions: its grown people, living in it, in the
 * census's order, and the day.
 */
public record QuestContext(VillageId village, List<Inhabitant> people, long day) {

    public QuestContext {
        Objects.requireNonNull(village, "village");
        people = List.copyOf(people);
    }

    /** The grown people of a census on {@code day}: those a mission may be about. */
    public static List<Inhabitant> grown(List<Inhabitant> living, long day) {
        return living.stream().filter(person -> person.living() && person.adult(day)).toList();
    }

    public Optional<Inhabitant> find(InhabitantId id) {
        return people.stream().filter(person -> person.id().equals(id)).findFirst();
    }
}
