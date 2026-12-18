package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.core.village.Census;
import com.devscafe.citymustgrow.core.village.Inhabitant;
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
        return talk(person, player, day, 0);
    }

    /**
     * As {@link #talk(InhabitantId, UUID, long)}; on the very first talk they meet the player with
     * {@code impression} (what they make of the player's conduct, {@link Conduct#firstImpression}).
     */
    public Relation talk(InhabitantId person, UUID player, long day, int impression) {
        var before = of(person, player);
        var met = before.lastTalk() < 0 && find(person, player).isEmpty() ? before.moved(impression) : before;
        return put(person, player, met.talked(day));
    }

    /**
     * What was done to someone of the village that the rest will hear of (Kingdom Come's crimes):
     * who it was done to, by whom, what, when, and who knew of it at once.
     */
    public record Word(InhabitantId person, UUID player, Deed deed, long day, List<InhabitantId> knew) {

        public Word {
            Objects.requireNonNull(person, "person");
            Objects.requireNonNull(player, "player");
            Objects.requireNonNull(deed, "deed");
            knew = List.copyOf(knew);
        }
    }

    /** Non-kin who saw a blow think this the worse of the player (the village at large does not, for a blow). */
    public static final int WITNESSED_HURT = -3;

    private final List<Word> words = new ArrayList<>();

    /**
     * The player did {@code deed} to {@code person} on {@code day}, seen by {@code witnesses} (people of
     * the village). The person (if they live), the witnesses and the kin among them know it at once;
     * the rest hear of it the next day ({@link #spread}), at half the weight. Unseen, and the person
     * dead, nobody ever knows who did it. Whether anyone knows it was the player.
     */
    public boolean deed(Census census, InhabitantId person, UUID player, Deed deed, long day, java.util.Set<InhabitantId> witnesses) {
        boolean victimTells = deed != Deed.KILLED;
        if (witnesses.isEmpty() && !victimTells) {
            return false;
        }
        var target = census.find(person);
        if (deed.toPerson() != 0 && victimTells) {
            put(person, player, of(person, player).moved(deed.toPerson()));
        }
        if (deed == Deed.HURT) {
            remember(person, player, Memory.of(Memory.Kind.HURT, day));
        }
        var knew = new ArrayList<InhabitantId>();
        knew.add(person);
        for (var witness : witnesses) {
            var other = census.find(witness).filter(Inhabitant::living);
            if (other.isEmpty() || witness.equals(person)) {
                continue;
            }
            knew.add(witness);
            boolean kin = target.isPresent() && isKin(census, target.get(), other.get());
            int delta = kin ? deed.toKin() : deed == Deed.HURT ? WITNESSED_HURT : deed.toVillage();
            put(witness, player, of(witness, player).moved(delta));
            if (kin) {
                remember(witness, player, Memory.of(deed == Deed.KILLED ? Memory.Kind.KIN_KILLED : Memory.Kind.KIN_HURT, day));
            }
        }
        words.add(new Word(person, player, deed, day, knew));
        return true;
    }

    /** The words of past days reach those who did not know: half the weight, kin remembering it. */
    public void spread(Census census, long day) {
        for (var word : List.copyOf(words)) {
            if (word.day() >= day) {
                continue;
            }
            words.remove(word);
            var target = census.find(word.person());
            for (var other : census.livingPeople()) {
                if (word.knew().contains(other.id())) {
                    continue;
                }
                boolean kin = target.isPresent() && isKin(census, target.get(), other);
                int delta = (kin ? word.deed().toKin() : word.deed().toVillage()) / 2;
                if (delta != 0) {
                    put(other.id(), word.player(), of(other.id(), word.player()).moved(delta));
                }
                if (kin && word.deed() != Deed.FAVOUR_DONE) {
                    remember(other.id(), word.player(), Memory.of(word.deed() == Deed.KILLED ? Memory.Kind.KIN_KILLED
                            : Memory.Kind.KIN_HURT, word.day()));
                }
            }
        }
    }

    /** Words not spread yet, for saving. */
    public List<Word> words() {
        return List.copyOf(words);
    }

    public void restoreWords(List<Word> saved) {
        words.clear();
        words.addAll(saved);
    }

    private static boolean isKin(Census census, Inhabitant target, Inhabitant other) {
        return census.kin(target, other) || target.spouse().filter(other.id()::equals).isPresent();
    }

    /** {@code person} would not talk of {@code topic} today: what the player may press them on. */
    public void refused(InhabitantId person, UUID player, Conversation.Topic topic, long day) {
        setTies(person, player, ties(person, player).refusing(topic, day));
    }

    /** The player pressed {@code person} on {@code day}, which moved them by {@code delta}. */
    public Relation pressed(InhabitantId person, UUID player, int delta, long day) {
        var relation = put(person, player, of(person, player).moved(delta));
        setTies(person, player, ties(person, player).pressed(day));
        return relation;
    }

    /** Moves the relation by {@code delta}: what courting and marrying do. */
    public Relation moved(InhabitantId person, UUID player, int delta) {
        return put(person, player, of(person, player).moved(delta));
    }

    /** {@code person} will not hear of courting before {@code day}. */
    public void closeCourting(InhabitantId person, UUID player, long day) {
        setTies(person, player, ties(person, player).closedUntil(day));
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

    /** Favours not done in time are given up by {@code day}: the players who left one undone, once each. */
    public List<UUID> expire(long day) {
        var abandoned = new ArrayList<UUID>();
        known.values().forEach(players -> players.replaceAll((player, entry) -> {
            if (entry.favour().filter(favour -> favour.stale(day)).isPresent()) {
                abandoned.add(player);
            }
            return new Known(entry.relation(), entry.favour().filter(favour -> !favour.stale(day)), entry.ties());
        }));
        return List.copyOf(abandoned);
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
