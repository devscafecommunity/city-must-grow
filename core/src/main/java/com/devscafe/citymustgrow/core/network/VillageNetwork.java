package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.colony.ColonyBook;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * Aggregate of the village network of one dimension: how fond villages are of each other
 * (affinity per {@link Link}), the caravans on the road and the roads planned between villages.
 * Like {@code Village}, it is mutated on the server thread only; {@link #snapshot()} shares it.
 */
public final class VillageNetwork {

    /** {@link #nextDay()} of a network that has not seen the clock yet. */
    public static final long NOT_STARTED = Long.MIN_VALUE;

    private final TreeMap<Link, Integer> affinity = new TreeMap<>();
    private final List<Caravan> caravans = new ArrayList<>();
    private final TreeMap<Link, Road> roads = new TreeMap<>();
    /** Day of the last caravan delivered between two villages: relations fade without trade. */
    private final TreeMap<Link, Long> lastContact = new TreeMap<>();
    /** Roads planned across land nobody had loaded yet: re-planned once it is known. */
    private final TreeSet<Link> blindRoads = new TreeSet<>();
    /** Lineages and colonization processes (R2.17): kept with the network, in its file. */
    private ColonyBook colonies = new ColonyBook();
    /** Windfalls of caravans: pity timers and the week's budget (R1.28, R1.29). */
    private WindfallLog windfalls = new WindfallLog();
    private long nextDay = NOT_STARTED;

    public static VillageNetwork restore(NetworkSnapshot snapshot) {
        var network = new VillageNetwork();
        network.nextDay = snapshot.nextDay();
        network.affinity.putAll(snapshot.affinity());
        network.caravans.addAll(snapshot.caravans());
        network.roads.putAll(snapshot.roads());
        network.lastContact.putAll(snapshot.lastContact());
        network.blindRoads.addAll(snapshot.blindRoads());
        network.colonies = ColonyBook.restore(snapshot.colonies());
        network.windfalls = WindfallLog.restore(snapshot.windfalls());
        return network;
    }

    /** Who descends from whom, and who is looking for a site. */
    public ColonyBook colonies() {
        return colonies;
    }

    public WindfallLog windfalls() {
        return windfalls;
    }

    public boolean started() {
        return nextDay != NOT_STARTED;
    }

    /** The first game day the network has not traded yet. */
    public long nextDay() {
        return nextDay;
    }

    public void startAt(long day) {
        nextDay = day;
    }

    /** Moves the network clock forward, e.g. past days skipped by a capped catch-up. */
    public void skipTo(long day) {
        nextDay = Math.max(nextDay, day);
    }

    public int affinity(Link link) {
        return affinity.getOrDefault(link, 0);
    }

    public void restoreAffinity(Link link, int value) {
        affinity.put(link, value);
    }

    void strengthen(Link link, int max) {
        affinity.put(link, Math.min(max, affinity(link) + 1));
    }

    /** Raises or lowers a relation, within {@code 0..max} (help in a fight, a robbed caravan). */
    public void adjustAffinity(Link link, int delta, int max) {
        affinity.put(link, Math.clamp((long) affinity(link) + delta, 0, max));
    }

    /** Day of the last caravan delivered between the two villages, if any. */
    public OptionalLong lastContact(Link link) {
        var day = lastContact.get(link);
        return day == null ? OptionalLong.empty() : OptionalLong.of(day);
    }

    void touch(Link link, long day) {
        lastContact.merge(link, day, Math::max);
    }

    /**
     * Relations without a caravan for {@code decayDays} lose a point, then another every
     * {@code decayDays} more. A relation never met before starts counting today.
     */
    void fade(long day, int decayDays) {
        for (var link : List.copyOf(affinity.keySet())) {
            long since = day - lastContact.computeIfAbsent(link, unseen -> day);
            if (since > 0 && since % decayDays == 0 && affinity(link) > 0) {
                affinity.put(link, affinity(link) - 1);
            }
        }
    }

    /** Takes a caravan off the road (it arrived early, or was robbed); false if it was not on it. */
    public boolean remove(Caravan caravan) {
        return caravans.remove(caravan);
    }

    /** Caravans on the road, in the order they left. */
    public List<Caravan> caravans() {
        return Collections.unmodifiableList(caravans);
    }

    void dispatch(Caravan caravan) {
        caravans.add(caravan);
    }

    /** Removes and returns the caravans accepted by {@code due}, in the order they left. */
    List<Caravan> arrivals(Predicate<Caravan> due) {
        var arrived = caravans.stream().filter(due).toList();
        caravans.removeAll(arrived);
        return arrived;
    }

    /** Goods already travelling to {@code village}. */
    Map<ResourceId, Long> incoming(VillageId village) {
        var goods = new TreeMap<ResourceId, Long>();
        caravans.stream()
                .filter(caravan -> caravan.to().equals(village))
                .forEach(caravan -> caravan.goods().forEach((good, n) -> goods.merge(good, n, Long::sum)));
        return goods;
    }

    public NavigableMap<Link, Road> roads() {
        return Collections.unmodifiableNavigableMap(roads);
    }

    /** The villages a road joins {@code village} to, in village order. */
    public List<VillageId> linked(VillageId village) {
        return roads.keySet().stream().filter(link -> link.involves(village)).map(link -> link.other(village)).sorted().toList();
    }

    /** The villages {@code village} looks out to: the colonies it founded and those a road joins it to, each once. */
    public List<VillageId> allies(VillageId village) {
        var allies = new TreeSet<>(colonies.coloniesOf(village));
        allies.addAll(linked(village));
        return List.copyOf(allies);
    }

    public Optional<Road> road(Link link) {
        return Optional.ofNullable(roads.get(link));
    }

    public void addRoad(Link link, Road road) {
        roads.put(link, road);
        blindRoads.remove(link);
    }

    /** A road planned partly across unloaded land: kept, but re-planned once the land is known. */
    public void addBlindRoad(Link link, Road road) {
        roads.put(link, road);
        blindRoads.add(link);
    }

    public NavigableSet<Link> blindRoads() {
        return Collections.unmodifiableNavigableSet(blindRoads);
    }

    /** Drops the relations and roads of villages that no longer exist. Caravans still finish their trip. */
    void keepOnly(Set<VillageId> alive) {
        affinity.keySet().removeIf(link -> !alive.contains(link.first()) || !alive.contains(link.second()));
        roads.keySet().removeIf(link -> !alive.contains(link.first()) || !alive.contains(link.second()));
        lastContact.keySet().removeIf(link -> !alive.contains(link.first()) || !alive.contains(link.second()));
        blindRoads.removeIf(link -> !alive.contains(link.first()) || !alive.contains(link.second()));
        colonies.state().lineages().keySet().stream().filter(village -> !alive.contains(village))
                .forEach(colonies::forget);
        colonies.uncrownAllBut(alive);
    }

    /** Erases a village from the network: its relations, roads and every caravan to or from it. */
    public void forget(VillageId village) {
        affinity.keySet().removeIf(link -> link.involves(village));
        roads.keySet().removeIf(link -> link.involves(village));
        caravans.removeIf(caravan -> caravan.involves(village));
        lastContact.keySet().removeIf(link -> link.involves(village));
        blindRoads.removeIf(link -> link.involves(village));
        colonies.forget(village);
        windfalls.forget(village);
    }

    public NetworkSnapshot snapshot() {
        return new NetworkSnapshot(nextDay, affinity, caravans, roads, lastContact, blindRoads, colonies.state(), windfalls.state());
    }
}
