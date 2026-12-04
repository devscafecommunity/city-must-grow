package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.Neighbourhood;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.network.NetworkStore;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadPlanner;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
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
    private final NetworkSettings settings;
    private final Set<Link> attempted = new HashSet<>();

    public RoadPlanning(VillageRepository repository, NetworkStore store, RoadPlanner planner, NetworkSettings settings) {
        this.repository = repository;
        this.store = store;
        this.planner = planner;
        this.settings = settings;
    }

    /** Plans the first missing road between friends (in link order); returns its link if a road was found. */
    public Optional<Link> planNext(RoadGround ground) {
        var network = store.network();
        var villages = byId();
        return lanes(villages)
                .filter(link -> network.affinity(link) >= settings.roadAffinity())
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
                    store.network().addRoad(link, road);
                    store.changed();
                    return link;
                });
    }

    private Map<VillageId, Village> byId() {
        return repository.all().stream().collect(Collectors.toMap(Village::id, Function.identity()));
    }

    private Stream<Link> lanes(Map<VillageId, Village> villages) {
        return Neighbourhood.of(List.copyOf(villages.values()), settings.neighbourRadius()).lanes().stream()
                .map(Neighbourhood.Lane::link);
    }
}
