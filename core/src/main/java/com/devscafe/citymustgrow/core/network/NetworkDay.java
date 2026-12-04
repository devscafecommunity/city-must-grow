package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * One day of the village network: caravans due today unload, then every pair of neighbours
 * exchanges what one spares and the other lacks. Pure and deterministic: lanes are served by
 * affinity (dearest first), then distance, then id, and goods only ever move between a stock and
 * a caravan, never appear or vanish.
 */
public final class NetworkDay {

    private final TradeNeeds needs;
    private final NetworkSettings settings;

    public NetworkDay(TradeNeeds needs, NetworkSettings settings) {
        this.needs = needs;
        this.settings = settings;
    }

    /** Runs day {@code day}; returns the number of caravans that set off. */
    public int run(VillageNetwork network, NavigableMap<VillageId, Village> villages, long day) {
        deliver(network, villages, caravan -> caravan.arrivalDay() <= day);
        network.keepOnly(villages.keySet());
        network.fade(day, settings.affinityDecayDays());
        return trade(network, villages, day, village -> true);
    }

    /** Unloads the caravans accepted by {@code due} now; returns how many arrived. */
    public int deliver(VillageNetwork network, NavigableMap<VillageId, Village> villages, Predicate<Caravan> due) {
        var arrived = network.arrivals(due);
        arrived.forEach(caravan -> unload(network, villages, caravan));
        return arrived.size();
    }

    /**
     * A caravan was attacked on the road and robbed: it is off the road, half its goods (rounded
     * down, per good) reach the destination anyway, and the relation loses
     * {@link NetworkSettings#caravanLossAffinity()} points. Returns the goods lost.
     */
    public Map<ResourceId, Long> rob(VillageNetwork network, NavigableMap<VillageId, Village> villages, Caravan caravan) {
        if (!network.remove(caravan)) {
            return Map.of();
        }
        var saved = new TreeMap<ResourceId, Long>();
        var lost = new TreeMap<ResourceId, Long>();
        caravan.goods().forEach((good, n) -> {
            if (n / 2 > 0) {
                saved.put(good, n / 2);
            }
            lost.put(good, n - n / 2);
        });
        if (!saved.isEmpty()) {
            unload(network, villages, Caravan.of(caravan.from(), caravan.to(), saved, caravan.departureDay(),
                    caravan.arrivalDay()), false);
        }
        network.adjustAffinity(Link.between(caravan.from(), caravan.to()), -settings.caravanLossAffinity(),
                settings.maxAffinity());
        return lost;
    }

    /** Only the trading half of a day, for the villages accepted by {@code senders}. */
    public int trade(VillageNetwork network, NavigableMap<VillageId, Village> villages, long day,
                     Predicate<VillageId> senders) {
        var lanes = new ArrayList<>(Neighbourhood.of(List.copyOf(villages.values()), settings.neighbourRadius()).lanes());
        lanes.sort(Comparator.comparingInt((Neighbourhood.Lane lane) -> -network.affinity(lane.link()))
                .thenComparingInt(Neighbourhood.Lane::distance)
                .thenComparing(Neighbourhood.Lane::link));
        int sent = 0;
        for (var lane : lanes) {
            var first = villages.get(lane.link().first());
            var second = villages.get(lane.link().second());
            sent += send(network, first, second, lane, day, senders) + send(network, second, first, lane, day, senders);
        }
        return sent;
    }

    private int send(VillageNetwork network, Village from, Village to, Neighbourhood.Lane lane, long day,
                     Predicate<VillageId> senders) {
        if (!senders.test(from.id())) {
            return 0;
        }
        var goods = TradeAgreement.offer(from, to, network.incoming(to.id()), needs,
                settings.capacity(network.affinity(lane.link())));
        if (goods.isEmpty()) {
            return 0;
        }
        goods.forEach((good, n) -> from.stockpile().withdrawUpTo(good, n));
        network.dispatch(Caravan.of(from.id(), to.id(), goods, day, day + settings.travelDays(lane.distance())));
        return 1;
    }

    /** At the destination; back home if it is gone; lost only if both villages are. */
    private void unload(VillageNetwork network, NavigableMap<VillageId, Village> villages, Caravan caravan) {
        unload(network, villages, caravan, true);
    }

    private void unload(VillageNetwork network, NavigableMap<VillageId, Village> villages, Caravan caravan,
                        boolean befriends) {
        var link = Link.between(caravan.from(), caravan.to());
        Optional.ofNullable(villages.get(caravan.to()))
                .ifPresentOrElse(destination -> {
                    caravan.goods().forEach(destination.stockpile()::deposit);
                    if (befriends) {
                        network.strengthen(link, settings.maxAffinity());
                    }
                    network.touch(link, caravan.arrivalDay());
                }, () -> Optional.ofNullable(villages.get(caravan.from()))
                        .ifPresent(home -> caravan.goods().forEach(home.stockpile()::deposit)));
    }
}
