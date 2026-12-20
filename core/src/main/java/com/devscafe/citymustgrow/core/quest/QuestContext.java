package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a source reads of a village to propose missions: its grown people, living in it, in the
 * census's order, the day, where it stands, and the troubles and chances the world round it holds
 * ({@link Lead}s, decision missoes §11).
 */
public record QuestContext(VillageId village, List<Inhabitant> people, long day, Position center, List<Lead> leads) {

    public QuestContext {
        Objects.requireNonNull(village, "village");
        people = List.copyOf(people);
        Objects.requireNonNull(center, "center");
        leads = List.copyOf(leads);
    }

    /** A village known only by its people. */
    public QuestContext(VillageId village, List<Inhabitant> people, long day) {
        this(village, people, day, Position.ORIGIN, List.of());
    }

    /** Its leads of the sort {@code kind}, in the order the server found them (the nearest first). */
    public <L extends Lead> List<L> leads(Class<L> kind) {
        return leads.stream().filter(kind::isInstance).map(kind::cast).toList();
    }

    /** The grown people of a census on {@code day}: those a mission may be about. */
    public static List<Inhabitant> grown(List<Inhabitant> living, long day) {
        return living.stream().filter(person -> person.living() && person.adult(day)).toList();
    }

    public Optional<Inhabitant> find(InhabitantId id) {
        return people.stream().filter(person -> person.id().equals(id)).findFirst();
    }
}
