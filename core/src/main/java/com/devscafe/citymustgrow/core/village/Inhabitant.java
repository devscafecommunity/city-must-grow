package com.devscafe.citymustgrow.core.village;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * One person of the village's {@link Census}: a villager (or, later, an actor) with a name, a
 * family and a place in the village's history.
 *
 * @param id      stable identity in the census; it outlives the body in the world
 * @param given   given name
 * @param family  family name; children take one of their parents'
 * @param parents zero, one or two inhabitants (possibly pruned from the census, or of another village)
 * @param spouse  the inhabitant they are married to, if any
 * @param born    the day they were born (newcomers: an estimate of it)
 * @param state   living, gone from the village, or dead
 * @param since   the day the state last changed (for the living: the day they came)
 * @param body    the UUID of the entity in the world standing for them, once there is one
 */
public record Inhabitant(InhabitantId id, String given, String family, List<InhabitantId> parents,
                         Optional<InhabitantId> spouse, long born, State state, long since, Optional<UUID> body) {

    public enum State { LIVING, LEFT, DEAD }

    public Inhabitant {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(given, "given");
        Objects.requireNonNull(family, "family");
        parents = List.copyOf(parents);
        if (parents.size() > 2) {
            throw new IllegalArgumentException("at most two parents: " + parents);
        }
        Objects.requireNonNull(spouse, "spouse");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(body, "body");
    }

    public String fullName() {
        return given + " " + family;
    }

    public boolean living() {
        return state == State.LIVING;
    }

    /** Grown up by {@code day} (a vanilla baby grows up in a day). */
    public boolean adult(long day) {
        return day - born >= Census.ADULT_DAYS;
    }

    Inhabitant withState(State next, long day) {
        return new Inhabitant(id, given, family, parents, spouse, born, next, day, body);
    }

    Inhabitant withSpouse(Optional<InhabitantId> next) {
        return new Inhabitant(id, given, family, parents, next, born, state, since, body);
    }

    Inhabitant withBody(Optional<UUID> next) {
        return new Inhabitant(id, given, family, parents, spouse, born, state, since, next);
    }
}
