package com.devscafe.citymustgrow.core.party;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.troop.Experience;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * One player's party as the caravan master keeps it (decision mestre-da-caravana), beside their
 * retinue ({@link Retinue}, the taverns' truth of who follows): what each member was told, how far
 * each has come, the prisoners in the caravan and the last day served.
 *
 * @param stances      what members were told; one not here follows
 * @param progress     how far members have come; one not here just joined
 * @param prisoners    the prisoners, in the order taken
 * @param nextPrisoner the number the next prisoner is given
 * @param servedUntil  the last day of the world counted as served
 */
public record Party(Map<String, Stance> stances, Map<String, Progress> progress, List<Prisoner> prisoners, int nextPrisoner,
                    long servedUntil) {

    /** Nobody told anything, no prisoners, never served. */
    public static final Party NONE = new Party(Map.of(), Map.of(), List.of(), 0, Long.MIN_VALUE);

    public Party {
        stances = java.util.Collections.unmodifiableMap(new TreeMap<>(stances));
        progress = java.util.Collections.unmodifiableMap(new TreeMap<>(progress));
        prisoners = List.copyOf(prisoners);
        if (prisoners.stream().map(Prisoner::id).distinct().count() != prisoners.size()) {
            throw new IllegalArgumentException("two prisoners of one id: " + prisoners);
        }
    }

    /** What the member {@code id} was told. */
    public Stance stance(String id) {
        return stances.getOrDefault(id, Stance.FOLLOW);
    }

    /** The party with the member {@code id} told {@code stance}. */
    public Party order(String id, Stance stance) {
        var told = new TreeMap<>(stances);
        if (stance == Stance.FOLLOW) {
            told.remove(id);
        } else {
            told.put(id, stance);
        }
        return new Party(told, progress, prisoners, nextPrisoner, servedUntil);
    }

    /** What the member is paid each day, by what they were told. */
    public int wage(Retinue.Member member) {
        return stance(member.id()).wage(member.wage());
    }

    /** What {@code retinue} is paid each day, by what each was told. */
    public int dailyWages(Retinue retinue) {
        return retinue.members().stream().mapToInt(this::wage).sum();
    }

    /** How far the member {@code id} has come. */
    public Progress progress(String id) {
        return progress.getOrDefault(id, Progress.NEW);
    }

    /** The party with the member {@code id} come as far as {@code reached}. */
    public Party withProgress(String id, Progress reached) {
        var kept = new TreeMap<>(progress);
        kept.put(id, reached);
        return new Party(stances, kept, prisoners, nextPrisoner, servedUntil);
    }

    /** The party with {@code xp} more for the member {@code id}. */
    public Party gain(String id, long xp) {
        return xp <= 0 ? this : withProgress(id, Growth.gain(progress(id), xp));
    }

    /** The party forgetting every member but {@code members} (those who left the retinue); its prisoners stay. */
    public Party keepOnly(Collection<String> members) {
        var told = new TreeMap<>(stances);
        told.keySet().retainAll(members);
        var kept = new TreeMap<>(progress);
        kept.keySet().retainAll(members);
        return new Party(told, kept, prisoners, nextPrisoner, servedUntil);
    }

    /** The party counted as served through {@code day}. */
    public Party served(long day) {
        return new Party(stances, progress, prisoners, nextPrisoner, day);
    }

    /**
     * The days served by {@code today}: each member with a body gains a day's experience for each
     * (at most {@link Experience#MAX_DAYS_AT_ONCE} at once); the stashed learn nothing. A party never
     * served starts counting today.
     */
    public Party serve(Retinue retinue, long today) {
        if (servedUntil == Long.MIN_VALUE) {
            return served(today);
        }
        if (today <= servedUntil) {
            return this;
        }
        long xp = Experience.forDays(today - servedUntil, false);
        var served = this;
        for (var member : retinue.members()) {
            if (stance(member.id()).bodied()) {
                served = served.gain(member.id(), xp);
            }
        }
        return served.served(today);
    }

    // --- Prisoners ---

    public Optional<Prisoner> prisoner(String id) {
        return prisoners.stream().filter(prisoner -> prisoner.id().equals(id)).findFirst();
    }

    /** The party with a prisoner more, of {@code persona} and {@code tier}, taken on {@code day}. */
    public Party capture(ResourceId persona, int tier, long day) {
        var taken = new ArrayList<>(prisoners);
        taken.add(new Prisoner("p" + nextPrisoner, persona, tier, day, Prisoner.NEVER));
        return new Party(stances, progress, taken, nextPrisoner + 1, servedUntil);
    }

    /** The party without the prisoner {@code id} (released, ransomed or joined). */
    public Party release(String id) {
        return withPrisoners(prisoners.stream().filter(prisoner -> !prisoner.id().equals(id)).toList());
    }

    /** The party with the prisoner {@code id} asked to join on {@code day}. */
    public Party tried(String id, long day) {
        return withPrisoners(prisoners.stream()
                .map(prisoner -> prisoner.id().equals(id)
                        ? new Prisoner(prisoner.id(), prisoner.persona(), prisoner.tier(), prisoner.since(), day) : prisoner)
                .toList());
    }

    /** The party with {@code kept} for prisoners. */
    public Party withPrisoners(List<Prisoner> kept) {
        return new Party(stances, progress, kept, nextPrisoner, servedUntil);
    }
}
