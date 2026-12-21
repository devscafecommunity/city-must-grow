package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/**
 * A mission a player took: the offer it was (source, village, origin, roles, twist), when it was
 * taken and by when it must be settled, which steps of its plan are done, and how it went. Its plan
 * is not kept: the source makes it again from the offer, the same every time.
 *
 * @param done    the indexes of the plan's steps done, in order
 * @param outcome the choice it was settled by; empty until then
 * @param places  the places it sends the player to, by name (decision missoes §11)
 * @param tally   how far each counted step has got, by index (the foes killed so far)
 */
public record Quest(long id, String source, VillageId village, String origin, UUID player, Map<String, InhabitantId> roles,
                    String twist, long accepted, long deadline, List<Integer> done, State state, String outcome,
                    Map<String, Place> places, Map<Integer, Integer> tally) {

    /** Where a mission stands. */
    public enum State {
        /** Taken, being done. */
        ACTIVE,
        /** Settled by one of its choices. */
        DONE,
        /** Given up, out of time, or no longer possible. */
        FAILED
    }

    public Quest {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(village, "village");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(twist, "twist");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(outcome, "outcome");
        roles = Collections.unmodifiableMap(new LinkedHashMap<>(roles));
        done = List.copyOf(new TreeSet<>(done));
        places = Collections.unmodifiableMap(new TreeMap<>(places));
        tally = Collections.unmodifiableMap(new TreeMap<>(tally));
    }

    /** A mission that sends the player to no place. */
    public Quest(long id, String source, VillageId village, String origin, UUID player, Map<String, InhabitantId> roles,
                 String twist, long accepted, long deadline, List<Integer> done, State state, String outcome) {
        this(id, source, village, origin, player, roles, twist, accepted, deadline, done, state, outcome, Map.of(), Map.of());
    }

    /** The offer it was taken as: what its source makes the plan of. */
    public QuestOffer offer() {
        return new QuestOffer(source, village, origin, roles, twist, places);
    }

    public InhabitantId giver() {
        return roles.get(QuestOffer.GIVER);
    }

    public boolean active() {
        return state == State.ACTIVE;
    }

    /** Whether the plan's step {@code index} is done. */
    public boolean done(int index) {
        return done.contains(index);
    }

    /** How many days are left on {@code day}; none once past the deadline. */
    public long daysLeft(long day) {
        return Math.max(0, deadline - day);
    }

    /** How far the counted step {@code index} has got. */
    public int tally(int index) {
        return tally.getOrDefault(index, 0);
    }

    Quest withDone(int index) {
        var more = new TreeSet<>(done);
        more.add(index);
        return new Quest(id, source, village, origin, player, roles, twist, accepted, deadline, List.copyOf(more), state, outcome,
                places, tally);
    }

    Quest withTally(int index, int count) {
        var more = new TreeMap<>(tally);
        more.put(index, count);
        return new Quest(id, source, village, origin, player, roles, twist, accepted, deadline, done, state, outcome, places, more);
    }

    Quest ended(State next, String how) {
        return new Quest(id, source, village, origin, player, roles, twist, accepted, deadline, done, next, how, places, tally);
    }
}
