package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The people of a village, by name: the village's population is how many of them live
 * ({@link #living()}). Newcomers, births, departures and deaths all go through here, so the count
 * and the names never disagree; the world adapter binds each inhabitant to a body (a villager)
 * and reports the bodies it finds or loses.
 *
 * <p>An inhabitant who takes up an office with tools ({@link #enlist}) is an actor in the world
 * and still one of the people: they count, keep their name and family, and go back to being a
 * villager when discharged. Soldiers have no children while they serve.
 *
 * <p>Parents and spouse make a family tree. The dead and the gone are kept only while they are
 * an ancestor of someone living, up to {@link #REMEMBERED_GENERATIONS} generations, so the save
 * does not grow without end.
 *
 * <p>Deterministic: names, ids and couples come from a stream derived from the village's seed and
 * a serial number, never from the village's own random stream (the simulation's draws stay as
 * they were before villages had a census).
 */
public final class Census {

    /** A vanilla baby grows up in a game day. */
    public static final int ADULT_DAYS = 1;
    /** How old a newcomer is taken to be when they come (they come grown). */
    public static final int NEWCOMER_AGE_DAYS = 20;
    /** Parents, grandparents and great-grandparents of the living are remembered. */
    public static final int REMEMBERED_GENERATIONS = 3;
    private static final int NAME_ATTEMPTS = 8;

    /** Persisted state: everyone remembered, in the order they came, and the next serial. */
    public record State(List<Inhabitant> people, long serial) {

        public static final State EMPTY = new State(List.of(), 0);

        public State {
            people = List.copyOf(people);
        }
    }

    private final long seed;
    private final PersonNamer namer;
    private final Map<InhabitantId, Inhabitant> people = new LinkedHashMap<>();
    private long serial;
    private int living;
    /** How many of the living bear each full name (a newcomer's name is drawn again if taken). */
    private final Map<String, Integer> livingNames = new TreeMap<>();

    public Census(long seed, PersonNamer namer) {
        this.seed = seed;
        this.namer = Objects.requireNonNull(namer, "namer");
    }

    public Census(long seed) {
        this(seed, PersonNamer.defaults());
    }

    public void restore(State state) {
        people.clear();
        state.people().forEach(person -> people.put(person.id(), person));
        serial = state.serial();
        living = 0;
        livingNames.clear();
        people.values().stream().filter(Inhabitant::living).forEach(this::countIn);
    }

    public State state() {
        return new State(List.copyOf(people.values()), serial);
    }

    /** How many live in the village: its population. */
    public int living() {
        return living;
    }

    /** Everyone remembered, living or not, in the order they came. */
    public List<Inhabitant> people() {
        return List.copyOf(people.values());
    }

    public List<Inhabitant> livingPeople() {
        return people.values().stream().filter(Inhabitant::living).toList();
    }

    public Optional<Inhabitant> find(InhabitantId id) {
        return Optional.ofNullable(people.get(id));
    }

    /** The inhabitant whose body is the entity {@code body}, living or not. */
    public Optional<Inhabitant> byBody(UUID body) {
        return people.values().stream().filter(person -> person.body().filter(body::equals).isPresent()).findFirst();
    }

    /** How many of the living serve the village's defense (soldiers, spotter, cleric). */
    public int inDefense() {
        return (int) people.values().stream().filter(person -> person.living() && person.inDefense()).count();
    }

    /** The living who serve as actors (hold an office), in the order they came. */
    public List<Inhabitant> serving() {
        return people.values().stream().filter(person -> person.living() && person.serving()).toList();
    }

    /**
     * Grown villagers who could take up an office: living, adult, already in the world and serving
     * in none, in the order they came.
     */
    public List<Inhabitant> enlistable(long day) {
        return people.values().stream()
                .filter(person -> person.living() && person.adult(day) && !person.serving() && person.body().isPresent())
                .toList();
    }

    /**
     * {@code id} takes up {@code office} (becomes an actor of that persona); {@code trade} is the
     * villager profession they leave, to go back to. The world adapter binds the new body.
     */
    public Inhabitant enlist(InhabitantId id, ResourceId office, Optional<ResourceId> trade) {
        var person = people.get(id);
        if (person == null || !person.living() || person.serving()) {
            throw new IllegalArgumentException("cannot enlist " + id);
        }
        var enlisted = person.withOffice(Optional.of(office), trade);
        set(enlisted);
        return enlisted;
    }

    /** {@code id}, serving, takes up {@code office} instead (a gatherer given another trade with tools). */
    public Inhabitant changeOffice(InhabitantId id, ResourceId office) {
        var person = people.get(id);
        if (person == null || !person.serving()) {
            throw new IllegalArgumentException("not serving: " + id);
        }
        var changed = person.withOffice(Optional.of(office), person.trade());
        set(changed);
        return changed;
    }

    /** {@code id} leaves their office and is a villager again (with the trade they had); returns them as they are now. */
    public Inhabitant discharge(InhabitantId id) {
        var person = people.get(id);
        if (person == null || !person.serving()) {
            throw new IllegalArgumentException("not serving: " + id);
        }
        var discharged = person.withOffice(Optional.empty(), person.trade());
        set(discharged);
        return discharged;
    }

    /** The living villagers with no body in the world yet, in the order they came (one serving always has one). */
    public List<Inhabitant> unbound() {
        return people.values().stream().filter(person -> person.living() && !person.serving() && person.body().isEmpty())
                .toList();
    }

    /** A grown newcomer with a family name of their own. */
    public Inhabitant arrive(long day) {
        var random = draw();
        var person = new Inhabitant(newId(random), "", namer.family(random), List.of(), Optional.empty(),
                day - NEWCOMER_AGE_DAYS, Inhabitant.State.LIVING, day, Optional.empty());
        return add(named(person, random));
    }

    /**
     * {@code count} children born today to the village's couples; singles marry if there are
     * fewer couples than births. A village with no possible couple has fatherless children:
     * they still count.
     */
    public List<Inhabitant> bear(int count, long day) {
        var born = new ArrayList<Inhabitant>();
        if (count <= 0) {
            return born;
        }
        var couples = couples(day);
        if (couples.size() < count) {
            marrySingles(day);
            couples = couples(day);
        }
        for (int i = 0; i < count; i++) {
            var random = draw();
            List<InhabitantId> parents = couples.isEmpty() ? List.of() : couples.get(random.nextInt(couples.size()));
            born.add(bornTo(parents, day, random));
        }
        return born;
    }

    /** A child seen in the world, of {@code parents} (none if unknown). */
    public Inhabitant bornTo(List<InhabitantId> parents, long day) {
        return bornTo(parents, day, draw());
    }

    private Inhabitant bornTo(List<InhabitantId> parents, long day, SimRandom random) {
        var known = parents.stream().map(people::get).filter(Objects::nonNull).toList();
        String family = known.isEmpty() ? namer.family(random) : known.get(random.nextInt(known.size())).family();
        var child = new Inhabitant(newId(random), "", family, parents, Optional.empty(), day,
                Inhabitant.State.LIVING, day, Optional.empty());
        return add(named(child, random));
    }

    /**
     * {@code count} people leave the village today: first those not yet in the world, then the
     * last to come, those serving last of all. Returns them as they were before leaving (for a village that takes them in).
     */
    public List<Inhabitant> depart(int count, long day) {
        var leaving = new ArrayList<Inhabitant>();
        var candidates = new ArrayList<>(unbound());
        var bound = new ArrayList<>(livingPeople().stream().filter(person -> !person.serving()).toList());
        bound.removeAll(candidates);
        var serving = new ArrayList<>(serving());
        serving.removeAll(candidates);
        Collections.reverse(candidates);
        Collections.reverse(bound);
        Collections.reverse(serving);
        candidates.addAll(bound);
        candidates.addAll(serving);
        for (var person : candidates) {
            if (leaving.size() == count) {
                break;
            }
            leaving.add(person);
        }
        var order = new TreeMap<InhabitantId, Integer>();
        people.keySet().forEach(id -> order.put(id, order.size()));
        leaving.sort(Comparator.comparingInt(person -> order.get(person.id())));
        leaving.forEach(person -> set(person.withState(Inhabitant.State.LEFT, day)));
        prune();
        return leaving;
    }

    /** People of another village come to live here as they are (names, families, bodies). */
    public void receive(Collection<Inhabitant> newcomers, long day) {
        for (var person : newcomers) {
            set(person.withState(Inhabitant.State.LIVING, day));
        }
    }

    public void die(InhabitantId id, long day) {
        var person = people.get(id);
        if (person != null && person.living()) {
            set(person.withState(Inhabitant.State.DEAD, day).withBody(Optional.empty()));
            prune();
        }
    }

    /** A dead or departed inhabitant is back (a cured zombie villager keeps its name), in {@code body}. */
    public void revive(InhabitantId id, UUID body, long day) {
        var person = people.get(id);
        if (person != null && !person.living()) {
            set(person.withState(Inhabitant.State.LIVING, day).withBody(Optional.of(body)));
        }
    }

    public void bind(InhabitantId id, UUID body) {
        var person = people.get(id);
        if (person == null) {
            throw new IllegalArgumentException("no inhabitant " + id);
        }
        set(person.withBody(Optional.of(body)));
    }

    /** The body is no longer theirs to look after (a departed one whose villager went away). */
    public void unbind(InhabitantId id) {
        var person = people.get(id);
        if (person != null) {
            set(person.withBody(Optional.empty()));
        }
        prune();
    }

    public void marry(InhabitantId first, InhabitantId second) {
        var a = people.get(first);
        var b = people.get(second);
        if (a == null || b == null || first.equals(second)) {
            throw new IllegalArgumentException("cannot marry " + first + " and " + second);
        }
        set(a.withSpouse(Optional.of(second)));
        set(b.withSpouse(Optional.of(first)));
    }

    /**
     * {@code person} marries someone from outside the village (a player, decision
     * vida-social-e-gente-propria §3): their spouse is an id the census does not know, and they are
     * no longer single for the village's matches.
     */
    public void wedOutsider(InhabitantId person, InhabitantId outsider) {
        var found = people.get(person);
        if (found == null || people.containsKey(outsider)) {
            throw new IllegalArgumentException("cannot wed " + person + " to " + outsider);
        }
        set(found.withSpouse(Optional.of(outsider)));
    }

    /** Close kin never marry: parent and child, or two who share a parent. */
    public boolean kin(Inhabitant a, Inhabitant b) {
        if (a.parents().contains(b.id()) || b.parents().contains(a.id())) {
            return true;
        }
        return a.parents().stream().anyMatch(b.parents()::contains);
    }

    /** The married couples of living adults, neither a soldier, each once, in the order the first of them came. */
    public List<List<InhabitantId>> couples(long day) {
        var couples = new ArrayList<List<InhabitantId>>();
        var seen = new TreeSet<InhabitantId>();
        for (var person : livingPeople()) {
            var spouse = person.spouse().map(people::get).filter(Inhabitant::living);
            if (spouse.isPresent() && person.adult(day) && spouse.get().adult(day) && !person.soldier()
                    && !spouse.get().soldier() && seen.add(person.id())
                    && seen.add(spouse.get().id())) {
                couples.add(List.of(person.id(), spouse.get().id()));
            }
        }
        return couples;
    }

    private void marrySingles(long day) {
        // A spouse the census does not know is someone from outside (a player): still married.
        Predicate<Inhabitant> single = person -> person.adult(day)
                && person.spouse().filter(spouse -> !people.containsKey(spouse) || people.get(spouse).living()).isEmpty();
        var singles = new ArrayList<>(livingPeople().stream().filter(single).toList());
        var random = draw();
        for (int i = singles.size() - 1; i > 0; i--) {
            Collections.swap(singles, i, random.nextInt(i + 1));
        }
        while (singles.size() >= 2) {
            var first = singles.removeFirst();
            for (var other : singles) {
                if (!kin(first, other)) {
                    marry(first.id(), other.id());
                    singles.remove(other);
                    break;
                }
            }
        }
    }

    /** Forgets the dead and the gone who are no ancestor of the living (a departed one still with a body stays). */
    void prune() {
        var keep = new TreeSet<InhabitantId>();
        var generation = new TreeSet<InhabitantId>();
        for (var person : people.values()) {
            if (person.living() || person.body().isPresent()) {
                keep.add(person.id());
                generation.add(person.id());
            }
        }
        for (int i = 0; i < REMEMBERED_GENERATIONS && !generation.isEmpty(); i++) {
            Set<InhabitantId> parents = new TreeSet<>();
            for (var id : generation) {
                var person = people.get(id);
                if (person != null) {
                    parents.addAll(person.parents());
                }
            }
            parents.removeAll(keep);
            keep.addAll(parents);
            generation = new TreeSet<>(parents);
        }
        people.keySet().retainAll(keep);
    }

    private Inhabitant named(Inhabitant person, SimRandom random) {
        String given = namer.given(random);
        for (int attempt = 1; attempt < NAME_ATTEMPTS && livingNames.containsKey(given + " " + person.family()); attempt++) {
            given = namer.given(random);
        }
        return new Inhabitant(person.id(), given, person.family(), person.parents(), person.spouse(), person.born(),
                person.state(), person.since(), person.body(), person.office(), person.trade());
    }

    private Inhabitant add(Inhabitant person) {
        set(person);
        return person;
    }

    private void set(Inhabitant person) {
        var was = people.put(person.id(), person);
        if (was != null && was.living()) {
            countOut(was);
        }
        if (person.living()) {
            countIn(person);
        }
    }

    private void countIn(Inhabitant person) {
        living++;
        livingNames.merge(person.fullName(), 1, Integer::sum);
    }

    private void countOut(Inhabitant person) {
        living--;
        livingNames.computeIfPresent(person.fullName(), (name, n) -> n == 1 ? null : n - 1);
    }

    private SimRandom draw() {
        return SimRandom.seeded(seed).fork(serial++);
    }

    private static InhabitantId newId(SimRandom random) {
        return new InhabitantId(new UUID(random.nextLong(), random.nextLong()));
    }
}
