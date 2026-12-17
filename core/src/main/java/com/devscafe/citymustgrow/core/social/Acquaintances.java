package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.core.village.Census;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Every relation between a village's people and the players (decision conversas-e-relacoes), and
 * the favours they asked of them. Nobody is here until something happened between them: a stranger
 * is {@link Relation#STRANGER}.
 */
public final class Acquaintances {

    /** One person and one player, as kept. */
    public record Entry(InhabitantId person, UUID player, Relation relation, Optional<Favour> favour) {

        public Entry {
            Objects.requireNonNull(person, "person");
            Objects.requireNonNull(player, "player");
            Objects.requireNonNull(relation, "relation");
            Objects.requireNonNull(favour, "favour");
        }
    }

    private record Known(Relation relation, Optional<Favour> favour) {
    }

    private final TreeMap<InhabitantId, TreeMap<UUID, Known>> known = new TreeMap<>();

    public Relation of(InhabitantId person, UUID player) {
        return find(person, player).map(Known::relation).orElse(Relation.STRANGER);
    }

    public Optional<Favour> favour(InhabitantId person, UUID player) {
        return find(person, player).flatMap(Known::favour);
    }

    /** The player talked with {@code person} on {@code day}; the relation now. */
    public Relation talk(InhabitantId person, UUID player, long day) {
        return put(person, player, of(person, player).talked(day));
    }

    /** The player gave {@code person} a gift worth {@code worth} on {@code day}; the relation now. */
    public Relation gift(InhabitantId person, UUID player, int worth, long day) {
        return put(person, player, of(person, player).gifted(worth, day));
    }

    /** {@code person} asked the player a favour. */
    public void ask(InhabitantId person, UUID player, Favour favour) {
        Objects.requireNonNull(favour, "favour");
        known.computeIfAbsent(person, id -> new TreeMap<>()).put(player, new Known(of(person, player), Optional.of(favour)));
    }

    /**
     * The player brought {@code count} of what {@code person}'s favour asks for: how many of them it
     * took (none if they asked nothing of the kind). Done, the favour is gone and the relation rises
     * by {@link Deed#FAVOUR}.
     */
    public int bring(InhabitantId person, UUID player, com.devscafe.citymustgrow.api.ResourceId item, int count) {
        var favour = favour(person, player).filter(open -> open.item().equals(item));
        if (favour.isEmpty() || count <= 0) {
            return 0;
        }
        int taken = Math.min(count, favour.get().remaining());
        var next = favour.get().bringing(taken);
        var relation = of(person, player);
        if (next.done()) {
            relation = relation.moved(Deed.FAVOUR_DONE.toPerson());
        }
        known.computeIfAbsent(person, id -> new TreeMap<>()).put(player,
                new Known(relation, next.done() ? Optional.empty() : Optional.of(next)));
        return taken;
    }

    /**
     * The player did {@code deed} to {@code person} of the village whose people {@code census} counts:
     * the person, their family (parents, children, siblings, spouse) and everyone else living there
     * remember it.
     */
    public void deed(Census census, InhabitantId person, UUID player, Deed deed) {
        var target = census.find(person);
        if (deed.toPerson() != 0) {
            put(person, player, of(person, player).moved(deed.toPerson()));
        }
        for (var other : census.livingPeople()) {
            if (other.id().equals(person)) {
                continue;
            }
            // Family: parent, child, sibling (the census's kin) or spouse.
            boolean kin = target.isPresent() && (census.kin(target.get(), other)
                    || target.get().spouse().filter(other.id()::equals).isPresent());
            int delta = kin ? deed.toKin() : deed.toVillage();
            if (delta != 0) {
                put(other.id(), player, of(other.id(), player).moved(delta));
            }
        }
    }

    /** Favours not done in time are given up by {@code day}. */
    public void expire(long day) {
        known.values().forEach(players -> players.replaceAll((player, entry) ->
                new Known(entry.relation(), entry.favour().filter(favour -> !favour.stale(day)))));
    }

    /** Keeps only the people {@code keep} accepts (the census's: the dead and gone are forgotten). */
    public void retain(Predicate<InhabitantId> keep) {
        known.keySet().removeIf(keep.negate());
    }

    /** Everything kept, for saving. */
    public List<Entry> entries() {
        var entries = new ArrayList<Entry>();
        known.forEach((person, players) -> players.forEach((player, entry) ->
                entries.add(new Entry(person, player, entry.relation(), entry.favour()))));
        return List.copyOf(entries);
    }

    public void restore(List<Entry> entries) {
        known.clear();
        entries.forEach(entry -> known.computeIfAbsent(entry.person(), id -> new TreeMap<>())
                .put(entry.player(), new Known(entry.relation(), entry.favour())));
    }

    private Optional<Known> find(InhabitantId person, UUID player) {
        return Optional.ofNullable(known.get(person)).map(players -> players.get(player));
    }

    private Relation put(InhabitantId person, UUID player, Relation relation) {
        var favour = favour(person, player);
        known.computeIfAbsent(person, id -> new TreeMap<>()).put(player, new Known(relation, favour));
        return relation;
    }
}
