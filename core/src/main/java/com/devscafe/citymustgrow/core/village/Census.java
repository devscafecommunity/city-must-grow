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
 *
 * <p>Couples are made by {@link Matchmaking}, not at random, and every marriage it makes (and every
 * one with a player) goes into the census's register ({@link #weddings()}), so the village's people
 * can tell how each couple came to be and how they fare.
 */
public final class Census {

    /** A vanilla baby grows up in a game day. */
    public static final int ADULT_DAYS = 1;
    /** How old a newcomer is taken to be when they come (they come grown). */
    public static final int NEWCOMER_AGE_DAYS = 20;
    /** Parents, grandparents and great-grandparents of the living are remembered. */
    public static final int REMEMBERED_GENERATIONS = 3;
    /** Of the marriages of people no longer remembered, the register keeps this many of the latest. */
    public static final int REMEMBERED_WEDDINGS = 16;
    private static final int NAME_ATTEMPTS = 8;

    /** Persisted state: everyone remembered, in the order they came, the next serial and the register of marriages. */
    public record State(List<Inhabitant> people, long serial, List<Wedding> weddings) {

        public static final State EMPTY = new State(List.of(), 0);

        public State {
            people = List.copyOf(people);
            weddings = List.copyOf(weddings);
        }

        /** A census saved before it kept a register of marriages. */
        public State(List<Inhabitant> people, long serial) {
            this(people, serial, List.of());
        }
    }

    private final long seed;
    private final PersonNamer namer;
    private final Map<InhabitantId, Inhabitant> people = new LinkedHashMap<>();
    private long serial;
    private int living;
    /** How many of the living bear each full name (a newcomer's name is drawn again if taken). */
    private final Map<String, Integer> livingNames = new TreeMap<>();
    /** The register of marriages, oldest first. */
    private final List<Wedding> weddings = new ArrayList<>();
    /** The marriages the last {@link #bear} made. */
    private List<Wedding> lastMatched = List.of();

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
        weddings.clear();
        weddings.addAll(state.weddings());
        lastMatched = List.of();
        living = 0;
        livingNames.clear();
        people.values().stream().filter(Inhabitant::ofTheVillage).forEach(this::countIn);
    }

    public State state() {
        return new State(List.copyOf(people.values()), serial, weddings);
    }

    /** How many live in the village: its population. Those away for a while (a couple that ran off) count: they come back. */
    public int living() {
        return living;
    }

    /** Everyone remembered, living or not, in the order they came. */
    public List<Inhabitant> people() {
        return List.copyOf(people.values());
    }

    /** The living who are in the village (not those away for a while), in the order they came. */
    public List<Inhabitant> livingPeople() {
        return people.values().stream().filter(Inhabitant::living).toList();
    }

    /** Those away for a while and coming back (a couple that ran off), in the order they came. */
    public List<Inhabitant> awayPeople() {
        return people.values().stream().filter(Inhabitant::away).toList();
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
     * {@code count} children born today to the village's couples; singles marry ({@link Matchmaking})
     * if there are fewer couples than births: every couple the matchmaking finds, as the old random
     * pairing married every single. A village with no possible couple has fatherless children: they
     * still count.
     */
    public List<Inhabitant> bear(int count, long day) {
        var born = new ArrayList<Inhabitant>();
        lastMatched = List.of();
        if (count <= 0) {
            return born;
        }
        var couples = couples(day);
        if (couples.size() < count) {
            lastMatched = matchmake(day, Integer.MAX_VALUE);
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
            weddings.replaceAll(wedding -> wedding.lasting() && wedding.of(id) ? wedding.endedOn(day) : wedding);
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
     * {@code first} and {@code second} marry on {@code day}, a marriage of {@code kind} begun as fond
     * as {@code affection}: it goes into the register. Returns the register's entry.
     */
    public Wedding marry(InhabitantId first, InhabitantId second, Wedding.Kind kind, long day, int affection) {
        marry(first, second);
        var wedding = new Wedding(first, people.get(first).given(), second, people.get(second).given(), kind, day, affection,
                false, -1);
        weddings.add(wedding);
        return wedding;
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

    /**
     * As {@link #wedOutsider(InhabitantId, InhabitantId)}, and into the register: a marriage of
     * {@code kind} on {@code day} with someone called {@code outsiderName}, begun as fond as
     * {@code affection}. Returns the register's entry.
     */
    public Wedding wedOutsider(InhabitantId person, InhabitantId outsider, String outsiderName, Wedding.Kind kind, long day,
                               int affection) {
        wedOutsider(person, outsider);
        var wedding = new Wedding(person, people.get(person).given(), outsider, outsiderName, kind, day, affection, true, -1);
        weddings.add(wedding);
        return wedding;
    }

    /** The register of marriages, oldest first: of the people remembered, and the latest of the rest. */
    public List<Wedding> weddings() {
        return List.copyOf(weddings);
    }

    /** The marriages the last {@link #bear} made (none if it needed none). */
    public List<Wedding> lastMatched() {
        return lastMatched;
    }

    /** The marriage {@code person} is in now, if the register has it. */
    public Optional<Wedding> weddingOf(InhabitantId person) {
        return weddings.reversed().stream().filter(wedding -> wedding.lasting() && wedding.of(person)).findFirst();
    }

    /**
     * The marriages the village talks of on {@code day}, as told: the recent ones (news), and those
     * with a tale to tell, the latest first. Ended marriages are told only while the loss is fresh.
     */
    public List<Wedding.Told> talkOfWeddings(long day) {
        return weddings.reversed().stream()
                .filter(wedding -> wedding.lasting() || day - wedding.ended() <= MOURNING_TOLD_DAYS)
                .map(wedding -> told(wedding, day))
                .filter(told -> told.recent() || told.tale().isPresent() || told.away())
                .toList();
    }

    /**
     * {@code wedding} as the village tells it on {@code day}: with the couple still away if they ran
     * off and are not back; a marriage that took one of the village away to another is told only while
     * it is news (how it fares there is not seen here).
     */
    private Wedding.Told told(Wedding wedding, long day) {
        var told = wedding.told(day);
        var first = people.get(wedding.first());
        var second = people.get(wedding.second());
        boolean here = first != null && first.ofTheVillage() || second != null && second.ofTheVillage();
        if (wedding.between() && !here && !told.recent()) {
            return new Wedding.Told(told.first(), told.second(), told.kind(), Optional.empty(), false, told.outsider(), false, told.abroad());
        }
        boolean away = (first != null && first.away()) && (wedding.outsider() || second != null && second.away());
        return away ? told.awayNow() : told;
    }

    /** A marriage ended by a death is talked of this many days after. */
    public static final long MOURNING_TOLD_DAYS = 14;

    /** Whether {@code person}'s spouse is gone (dead or left): a widow or widower, free to marry again after mourning. */
    public boolean widowed(Inhabitant person) {
        var spouse = person.spouse();
        if (spouse.isEmpty()) {
            return false;
        }
        var known = people.get(spouse.get());
        if (known != null) {
            return !known.ofTheVillage();
        }
        // A spouse forgotten by the census: widowed if the register says the marriage ended.
        return weddings.stream().anyMatch(wedding -> !wedding.lasting() && wedding.of(person.id()) && wedding.of(spouse.get()));
    }

    /** Whether {@code person}, widowed, has mourned long enough by {@code day} to marry again. */
    public boolean mourned(Inhabitant person, long day) {
        if (!widowed(person)) {
            return true;
        }
        var spouse = person.spouse().map(people::get);
        long lost = spouse.isPresent() ? spouse.get().since()
                : weddings.stream().filter(wedding -> wedding.of(person.id()) && !wedding.lasting()).mapToLong(Wedding::ended).max()
                        .orElse(Long.MIN_VALUE / 2);
        return day - lost >= Matchmaking.MOURNING_DAYS;
    }

    /** Whether {@code person} is free to marry on {@code day}: grown, living, and with no spouse, or widowed. */
    public boolean single(Inhabitant person, long day) {
        return person.living() && person.adult(day) && (person.spouse().isEmpty() || widowed(person));
    }

    /**
     * Whether {@code person}'s house is one of standing: they, a parent of theirs or someone of their
     * family name serves an office of the village.
     */
    public boolean standing(Inhabitant person) {
        return standing(person, housesOfStanding());
    }

    private boolean standing(Inhabitant person, Set<String> houses) {
        return houses.contains(person.family()) || person.parents().stream().map(people::get)
                .anyMatch(parent -> parent != null && parent.living() && parent.serving());
    }

    /** The family names of those serving an office. */
    private Set<String> housesOfStanding() {
        var houses = new TreeSet<String>();
        people.values().stream().filter(other -> other.living() && other.serving()).forEach(other -> houses.add(other.family()));
        return houses;
    }

    /** Whether the village has a cleric to give a dispensation. */
    public boolean hasCleric() {
        return people.values().stream().anyMatch(person -> person.living() && person.office().filter(Inhabitant.CLERIC::equals).isPresent());
    }

    /** Cousins share a grandparent (and are no closer kin): they marry only by a cleric's dispensation. */
    public boolean cousins(Inhabitant a, Inhabitant b) {
        if (kin(a, b)) {
            return false;
        }
        var grandparents = new TreeSet<InhabitantId>();
        for (var parent : a.parents()) {
            var known = people.get(parent);
            if (known != null) {
                grandparents.addAll(known.parents());
            }
        }
        for (var parent : b.parents()) {
            var known = people.get(parent);
            if (known != null && known.parents().stream().anyMatch(grandparents::contains)) {
                return true;
            }
        }
        return false;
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

    /** Up to {@code wanted} couples among the singles, by {@link Matchmaking}, wed and registered. */
    private List<Wedding> matchmake(long day, int wanted) {
        var singles = singles(day, false);
        var random = draw();
        var made = new ArrayList<Wedding>();
        for (var match : Matchmaking.match(singles, wanted, hasCleric(), this::cousins, this::kin, random)) {
            made.add(match.kind() == Wedding.Kind.ELOPEMENT ? elope(match.first().id(), match.second().id(), day, match.affection())
                    : marry(match.first().id(), match.second().id(), match.kind(), day, match.affection()));
        }
        return List.copyOf(made);
    }

    /**
     * {@code first} and {@code second} run off together on {@code day} against their families' will
     * and marry ({@link Wedding.Kind#ELOPEMENT}, as fond as {@code affection}): into the register, and
     * both away until they come back ({@link #comeBack}). Returns the register's entry.
     */
    public Wedding elope(InhabitantId first, InhabitantId second, long day, int affection) {
        var wedding = marry(first, second, Wedding.Kind.ELOPEMENT, day, affection);
        runOff(wedding, day);
        return wedding;
    }

    /**
     * A couple that ran off leaves the village for some days ({@link Wedding#awayDays}) and comes back
     * wed ({@link #comeBack}): away, they still count as the village's people, but have no body in the
     * world (the world adapter sends their bodies off and gives them new ones on their return). Those
     * serving an office do not run off: the village cannot spare them.
     */
    private void runOff(Wedding wedding, long day) {
        var a = people.get(wedding.first());
        var b = people.get(wedding.second());
        if (a == null || b == null || !a.living() || !b.living() || a.serving() || b.serving()) {
            return;
        }
        set(a.withState(Inhabitant.State.AWAY, day));
        set(b.withState(Inhabitant.State.AWAY, day));
    }

    /**
     * Those away whose time is up come back on {@code day}, wed: a couple that ran off is back
     * {@link Wedding#awayDays} after the wedding. Returns who came back, in the order they came.
     */
    public List<Inhabitant> comeBack(long day) {
        var back = new ArrayList<Inhabitant>();
        for (var person : awayPeople()) {
            long due = weddingOf(person.id()).filter(wedding -> wedding.kind() == Wedding.Kind.ELOPEMENT)
                    .map(Wedding::backOn).orElse(person.since());
            if (day >= due) {
                var home = person.withState(Inhabitant.State.LIVING, day);
                set(home);
                back.add(home);
            }
        }
        return back;
    }

    /**
     * The single people of the village on {@code day} as a match weighs them; {@code movable} keeps
     * only those free to move to another village (in no office: the village cannot spare those).
     */
    public List<Matchmaking.Single> singles(long day, boolean movable) {
        var houses = housesOfStanding();
        return livingPeople().stream().filter(person -> single(person, day) && (!movable || !person.serving()))
                .map(person -> new Matchmaking.Single(person, standing(person, houses), widowed(person), mourned(person, day)))
                .toList();
    }

    /**
     * {@code id} leaves the village on {@code day} to marry into another (§8.7): gone from this census
     * (their body, if any, is sent off by the world adapter) and the marriage in this register too,
     * as told here ({@link Wedding#abroadIn}). Returns them as they were.
     */
    public Inhabitant marryAway(InhabitantId id, Wedding wedding, long day) {
        var person = people.get(id);
        if (person == null || !person.living() || person.serving() || !wedding.of(id)) {
            throw new IllegalArgumentException("cannot marry away " + id);
        }
        set(person.withState(Inhabitant.State.LEFT, day));
        weddings.add(wedding);
        prune();
        return person;
    }

    /**
     * {@code newcomer}, of another village, comes on {@code day} to live here wed to {@code spouse},
     * one of the village (§8.7): the same person (the same id, name and family), with no body yet (the
     * world adapter gives them one by a bed). A couple that ran off is away first, both of them, and
     * comes back with the rest ({@link #comeBack}).
     */
    public Inhabitant marryIn(Inhabitant newcomer, InhabitantId spouse, Wedding wedding, long day) {
        var local = people.get(spouse);
        if (local == null || !local.living() || people.containsKey(newcomer.id()) || !wedding.of(newcomer.id()) || !wedding.of(spouse)) {
            throw new IllegalArgumentException("cannot marry " + newcomer.id() + " in to " + spouse);
        }
        var come = newcomer.withState(Inhabitant.State.LIVING, day).withBody(Optional.empty()).withOffice(Optional.empty(), Optional.empty())
                .withSpouse(Optional.of(spouse));
        set(come);
        set(local.withSpouse(Optional.of(newcomer.id())));
        weddings.add(wedding);
        if (wedding.kind() == Wedding.Kind.ELOPEMENT) {
            runOff(wedding, day);
        }
        return people.get(newcomer.id());
    }

    /** Whether the village has a house of standing named {@code family} (someone of it serves an office). */
    public boolean houseOfStanding(String family) {
        return housesOfStanding().contains(family);
    }

    /** Forgets the dead and the gone who are no ancestor of the living (a departed one still with a body stays; those away stay). */
    void prune() {
        var keep = new TreeSet<InhabitantId>();
        var generation = new TreeSet<InhabitantId>();
        for (var person : people.values()) {
            if (person.ofTheVillage() || person.body().isPresent()) {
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
        // The register keeps the marriages of those remembered, and the latest few of the rest.
        var kept = new ArrayList<Wedding>();
        int others = 0;
        for (var wedding : weddings.reversed()) {
            boolean remembered = people.containsKey(wedding.first()) || people.containsKey(wedding.second());
            if (remembered || others++ < REMEMBERED_WEDDINGS) {
                kept.add(wedding);
            }
        }
        weddings.clear();
        weddings.addAll(kept.reversed());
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
        if (was != null && was.ofTheVillage()) {
            countOut(was);
        }
        if (person.ofTheVillage()) {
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
