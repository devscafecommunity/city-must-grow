package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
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
    private long nextDay = NOT_STARTED;

    public static VillageNetwork restore(NetworkSnapshot snapshot) {
        var network = new VillageNetwork();
        network.nextDay = snapshot.nextDay();
        network.affinity.putAll(snapshot.affinity());
        network.caravans.addAll(snapshot.caravans());
        network.roads.putAll(snapshot.roads());
        return network;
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

    public Optional<Road> road(Link link) {
        return Optional.ofNullable(roads.get(link));
    }

    public void addRoad(Link link, Road road) {
        roads.put(link, road);
    }

    /** Drops the relations and roads of villages that no longer exist. Caravans still finish their trip. */
    void keepOnly(Set<VillageId> alive) {
        affinity.keySet().removeIf(link -> !alive.contains(link.first()) || !alive.contains(link.second()));
        roads.keySet().removeIf(link -> !alive.contains(link.first()) || !alive.contains(link.second()));
    }

    /** Erases a village from the network: its relations, roads and every caravan to or from it. */
    public void forget(VillageId village) {
        affinity.keySet().removeIf(link -> link.involves(village));
        roads.keySet().removeIf(link -> link.involves(village));
        caravans.removeIf(caravan -> caravan.involves(village));
    }

    public NetworkSnapshot snapshot() {
        return new NetworkSnapshot(nextDay, affinity, caravans, roads);
    }
}
