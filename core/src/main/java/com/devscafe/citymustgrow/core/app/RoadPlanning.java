package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.kernel.Ordered;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.Neighbourhood;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.network.NetworkStore;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadPlanner;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Use case: trade builds roads. Once two neighbouring villages are friends (affinity of at least
 * {@link NetworkSettings#roadAffinity()}), a road is planned between their centers, one plan per
 * call so the cost per tick stays bounded. A pair without a route (a sea between them) is tried
 * once per server run.
 */
public final class RoadPlanning {

    private final VillageRepository repository;
    private final NetworkStore store;
    private final RoadPlanner planner;
    private final Supplier<NetworkSettings> settings;
    private final Set<Link> attempted = new LinkedHashSet<>();
    private int nextBlind;

    public RoadPlanning(VillageRepository repository, NetworkStore store, RoadPlanner planner, NetworkSettings settings) {
        this(repository, store, planner, () -> settings);
    }

    /** @param settings asked on every use, so a reloaded data pack takes effect */
    public RoadPlanning(VillageRepository repository, NetworkStore store, RoadPlanner planner,
                        Supplier<NetworkSettings> settings) {
        this.repository = repository;
        this.store = store;
        this.planner = planner;
        this.settings = settings;
    }

    /**
     * Re-plans one road that was planned blind (across land nobody had loaded), once every column
     * of it is known: the route then follows the real ground (a lake found on the way, a hill).
     * Roads are taken in turn; returns the link if one was re-planned.
     */
    public Optional<Link> replanNextBlind(RoadGround ground) {
        var network = store.network();
        var blind = List.copyOf(network.blindRoads());
        if (blind.isEmpty()) {
            return Optional.empty();
        }
        var link = blind.get(Math.floorMod(nextBlind++, blind.size()));
        var current = network.road(link);
        if (current.isEmpty() || current.get().columns().stream()
                .anyMatch(point -> !ground.cell(point.x(), point.z()).ground().known())) {
            return Optional.empty();
        }
        var villages = byId();
        if (!villages.containsKey(link.first()) || !villages.containsKey(link.second())) {
            return Optional.empty();
        }
        if (plan(link, villages, ground).isEmpty()) {
            // No way across the real ground: keep the old road (paved where it can be), stop trying.
            network.addRoad(link, current.get());
            store.changed();
        }
        return Optional.of(link);
    }

    /** Plans the first missing road between friends (in link order); returns its link if a road was found. */
    public Optional<Link> planNext(RoadGround ground) {
        var network = store.network();
        var villages = byId();
        return lanes(villages)
                .filter(link -> network.affinity(link) >= settings.get().roadAffinity())
                .filter(link -> network.road(link).isEmpty() && !attempted.contains(link))
                .findFirst()
                .flatMap(link -> {
                    attempted.add(link);
                    return plan(link, villages, ground);
                });
    }

    /** Plans (or re-plans) the roads from {@code village} to all its neighbours now; returns those found. */
    public List<Link> planFor(VillageId village, RoadGround ground) {
        var villages = byId();
        return lanes(villages)
                .filter(link -> link.involves(village))
                .map(link -> plan(link, villages, ground))
                .flatMap(Optional::stream)
                .toList();
    }

    private Optional<Link> plan(Link link, Map<VillageId, Village> villages, RoadGround ground) {
        return planner.plan(villages.get(link.first()).site().center(), villages.get(link.second()).site().center(), ground)
                .map(road -> {
                    boolean blind = road.columns().stream()
                            .anyMatch(point -> !ground.cell(point.x(), point.z()).ground().known());
                    if (blind) {
                        store.network().addBlindRoad(link, road);
                    } else {
                        store.network().addRoad(link, road);
                    }
                    store.changed();
                    return link;
                });
    }

    private Map<VillageId, Village> byId() {
        return repository.all().stream().collect(Ordered.toMap(Village::id, Function.identity()));
    }

    private Stream<Link> lanes(Map<VillageId, Village> villages) {
        return Neighbourhood.of(List.copyOf(villages.values()), settings.get().neighbourRadius()).lanes().stream()
                .map(Neighbourhood.Lane::link);
    }
}
