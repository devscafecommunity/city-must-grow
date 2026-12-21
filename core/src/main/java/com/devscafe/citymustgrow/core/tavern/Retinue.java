package com.devscafe.citymustgrow.core.tavern;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The people who follow one player (decision tavernas-e-mercenarios §7): mercenaries hired by the
 * band and companions, in the order they joined, and the day through which their wages are paid.
 *
 * @param members    who follows, in the order they joined
 * @param paidUntil  the last day of the world their wages are paid for
 * @param nextNumber the number the next mercenary to join is given
 */
public record Retinue(List<Member> members, long paidUntil, int nextNumber) {

    /** No one follows. */
    public static final Retinue NONE = new Retinue(List.of(), Long.MIN_VALUE, 0);

    /** A mercenary or a companion. */
    public enum Kind { MERCENARY, COMPANION }

    /**
     * One who follows.
     *
     * @param id    unique in the retinue: {@code m<number>} for a mercenary, the companion's id for one
     * @param kind  a mercenary or a companion
     * @param troop the troop whose kit they wear
     * @param wage  what they are paid each day, set when they joined
     * @param since the day they joined
     */
    public record Member(String id, Kind kind, ResourceId troop, int wage, long since) {

        public Member {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(troop, "troop");
            if (wage < 0) {
                throw new IllegalArgumentException("a negative wage: " + id);
            }
        }
    }

    public Retinue {
        members = List.copyOf(members);
        if (members.stream().map(Member::id).distinct().count() != members.size()) {
            throw new IllegalArgumentException("two members of one id: " + members);
        }
    }

    public int size() {
        return members.size();
    }

    /** What the whole retinue is paid each day. */
    public int dailyWages() {
        return members.stream().mapToInt(Member::wage).sum();
    }

    /** Whether the companion {@code id} follows. */
    public boolean has(String id) {
        return members.stream().anyMatch(member -> member.kind() == Kind.COMPANION && member.id().equals(id));
    }

    public Optional<Member> member(String id) {
        return members.stream().filter(member -> member.id().equals(id)).findFirst();
    }

    /**
     * The retinue with {@code count} soldiers of {@code troop} more, at {@code wage} each, joined on
     * {@code day}. The first to join start their wages that day.
     */
    public Retinue hire(ResourceId troop, int count, int wage, long day) {
        var joined = new ArrayList<>(members);
        int number = nextNumber;
        for (int i = 0; i < count; i++) {
            joined.add(new Member("m" + number++, Kind.MERCENARY, troop, wage, day));
        }
        return new Retinue(joined, members.isEmpty() ? day : paidUntil, number);
    }

    /** The retinue with the companion {@code companion} more, joined on {@code day}. */
    public Retinue recruit(Companion companion, long day) {
        var joined = new ArrayList<>(members);
        joined.add(new Member(companion.id(), Kind.COMPANION, companion.troop(), companion.wage(), day));
        return new Retinue(joined, members.isEmpty() ? day : paidUntil, nextNumber);
    }

    /** The retinue without the member {@code id}. */
    public Retinue without(String id) {
        return new Retinue(members.stream().filter(member -> !member.id().equals(id)).toList(), paidUntil, nextNumber);
    }

    /** The retinue with the member {@code id} made a soldier of {@code troop} at {@code wage} (a promotion); the same if absent. */
    public Retinue promote(String id, ResourceId troop, int wage) {
        return new Retinue(members.stream()
                .map(member -> member.id().equals(id) ? new Member(id, member.kind(), troop, wage, member.since()) : member)
                .toList(), paidUntil, nextNumber);
    }
}
