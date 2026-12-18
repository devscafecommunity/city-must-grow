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
    public record Entry(InhabitantId person, UUID player, Relation relation, Optional<Favour> favour, Ties ties) {

        public Entry {
            Objects.requireNonNull(person, "person");
            Objects.requireNonNull(player, "player");
            Objects.requireNonNull(relation, "relation");
            Objects.requireNonNull(favour, "favour");
            Objects.requireNonNull(ties, "ties");
        }

        public Entry(InhabitantId person, UUID player, Relation relation, Optional<Favour> favour) {
            this(person, player, relation, favour, Ties.NONE);
        }
    }

    private record Known(Relation relation, Optional<Favour> favour, Ties ties) {
    }

    /** Gestures alone raise a relation up to here ({@link Gesture}): a joke a day makes no confidant. */
    public static final int GESTURE_CAP = 40;
    /** What others say of a player moves a relation only this near to nothing (word of mouth). */
    public static final int HEARSAY_CAP = 15;

    private final TreeMap<InhabitantId, TreeMap<UUID, Known>> known = new TreeMap<>();

    public Relation of(InhabitantId person, UUID player) {
        return find(person, player).map(Known::relation).orElse(Relation.STRANGER);
    }

    public Optional<Favour> favour(InhabitantId person, UUID player) {
        return find(person, player).flatMap(Known::favour);
    }

    /** What else {@code person} keeps of {@code player}. */
    public Ties ties(InhabitantId person, UUID player) {
        return find(person, player).map(Known::ties).orElse(Ties.NONE);
    }

    /** The player talked with {@code person} on {@code day}; the relation now. */
    public Relation talk(InhabitantId person, UUID player, long day) {
        return put(person, player, of(person, player).talked(day));
    }

    /** The player gave {@code person} a gift worth {@code worth} on {@code day}; the relation now. */
    public Relation gift(InhabitantId person, UUID player, int worth, long day) {
        return gift(person, player, worth, day, Optional.empty());
    }

    /**
     * As {@link #gift(InhabitantId, UUID, int, long)}, of {@code item}: a gift they love or dislike is
     * remembered.
     */
    public Relation gift(InhabitantId person, UUID player, int worth, long day, Optional<com.devscafe.citymustgrow.api.ResourceId> item) {
        var relation = put(person, player, of(person, player).gifted(worth, day));
        if (worth >= Tastes.LOVED || worth < 0) {
            remember(person, player, new Memory(worth < 0 ? Memory.Kind.DISLIKED_GIFT : Memory.Kind.LOVED_GIFT, day, item, false));
        }
        return relation;
    }

    /**
     * {@code player} made a gesture to {@code person} on {@code day} that moved them by {@code delta}:
     * a rise counts only below {@link #GESTURE_CAP}. The relation now.
     */
    public Relation gesture(InhabitantId person, UUID player, int delta, long day) {
        var before = of(person, player);
        int moved = delta > 0 ? Math.max(0, Math.min(delta, GESTURE_CAP - before.value())) : delta;
        var relation = put(person, player, before.moved(moved));
        setTies(person, player, ties(person, player).gestured(day));
        return relation;
    }

    /** {@code person} gave {@code player} a keepsake on {@code day}. */
    public void keepsake(InhabitantId person, UUID player, long day) {
        setTies(person, player, ties(person, player).gave(day));
    }

    /**
     * {@code person} heard someone speak of {@code player} on {@code day}, well ({@code delta} &gt; 0) or
     * ill: once a day, and only while they hardly know the player ({@link #HEARSAY_CAP}). Whether it
     * moved them.
     */
    public boolean hearsay(InhabitantId person, UUID player, int delta, long day) {
        var ties = ties(person, player);
        var relation = of(person, player);
        if (delta == 0 || ties.hearsayDay() == day || Math.abs(relation.value() + delta) > HEARSAY_CAP) {
            return false;
        }
        put(person, player, relation.moved(delta));
        setTies(person, player, ties.heard(day));
        return true;
    }

    /** {@code person} now remembers {@code memory} of {@code player} (the last thing is what is remembered). */
    public void remember(InhabitantId person, UUID player, Memory memory) {
        setTies(person, player, ties(person, player).remembering(memory));
    }

    /** {@code person} spoke of what they remember of {@code player}. */
    public void recalled(InhabitantId person, UUID player) {
        setTies(person, player, ties(person, player).recalled());
    }

    /** {@code person} asked the player a favour. */
    public void ask(InhabitantId person, UUID player, Favour favour) {
        Objects.requireNonNull(favour, "favour");
        known.computeIfAbsent(person, id -> new TreeMap<>()).put(player,
                new Known(of(person, player), Optional.of(favour), ties(person, player)));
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
                new Known(relation, next.done() ? Optional.empty() : Optional.of(next), ties(person, player)));
        if (next.done()) {
            remember(person, player, Memory.of(Memory.Kind.FAVOUR_DONE, favour.get().asked()));
        }
        return taken;
    }

    /**
     * The player did {@code deed} to {@code person} of the village whose people {@code census} counts:
     * the person, their family (parents, children, siblings, spouse) and everyone else living there
     * remember it.
     */
    public void deed(Census census, InhabitantId person, UUID player, Deed deed) {
        deed(census, person, player, deed, -1);
    }

    /** As {@link #deed(Census, InhabitantId, UUID, Deed)} on {@code day}: the person and their family remember it. */
    public void deed(Census census, InhabitantId person, UUID player, Deed deed, long day) {
        var target = census.find(person);
        if (deed.toPerson() != 0) {
            put(person, player, of(person, player).moved(deed.toPerson()));
        }
        if (day >= 0 && deed == Deed.HURT) {
            remember(person, player, Memory.of(Memory.Kind.HURT, day));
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
            if (kin && day >= 0 && deed != Deed.FAVOUR_DONE) {
                remember(other.id(), player, Memory.of(deed == Deed.KILLED ? Memory.Kind.KIN_KILLED : Memory.Kind.KIN_HURT, day));
            }
        }
    }

    /** Favours not done in time are given up by {@code day}. */
    public void expire(long day) {
        known.values().forEach(players -> players.replaceAll((player, entry) ->
                new Known(entry.relation(), entry.favour().filter(favour -> !favour.stale(day)), entry.ties())));
    }

    /** Keeps only the people {@code keep} accepts (the census's: the dead and gone are forgotten). */
    public void retain(Predicate<InhabitantId> keep) {
        known.keySet().removeIf(keep.negate());
    }

    /** Everything kept, for saving. */
    public List<Entry> entries() {
        var entries = new ArrayList<Entry>();
        known.forEach((person, players) -> players.forEach((player, entry) ->
                entries.add(new Entry(person, player, entry.relation(), entry.favour(), entry.ties()))));
        return List.copyOf(entries);
    }

    public void restore(List<Entry> entries) {
        known.clear();
        entries.forEach(entry -> known.computeIfAbsent(entry.person(), id -> new TreeMap<>())
                .put(entry.player(), new Known(entry.relation(), entry.favour(), entry.ties())));
    }

    private Optional<Known> find(InhabitantId person, UUID player) {
        return Optional.ofNullable(known.get(person)).map(players -> players.get(player));
    }

    private Relation put(InhabitantId person, UUID player, Relation relation) {
        var favour = favour(person, player);
        known.computeIfAbsent(person, id -> new TreeMap<>()).put(player, new Known(relation, favour, ties(person, player)));
        return relation;
    }

    private void setTies(InhabitantId person, UUID player, Ties ties) {
        known.computeIfAbsent(person, id -> new TreeMap<>()).put(player, new Known(of(person, player), favour(person, player), ties));
    }
}
