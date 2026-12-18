package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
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
    private final Windfalls windfalls;
    private final Absorption market;

    public NetworkDay(TradeNeeds needs, NetworkSettings settings) {
        this(needs, settings, Windfalls.NONE);
    }

    /** With caravan windfalls (R1.27): a trip that arrives may bring a lot of something rare, to either end. */
    public NetworkDay(TradeNeeds needs, NetworkSettings settings, Windfalls windfalls) {
        this(needs, settings, windfalls, null);
    }

    /**
     * With a market (R1.30): the destination buys the lot a trip won for it, as far as its demand and
     * treasury go, and the rest goes back to the sender. Without one the lot is a gift.
     */
    public NetworkDay(TradeNeeds needs, NetworkSettings settings, Windfalls windfalls,
                      Absorption market) {
        this.market = market;
        this.needs = needs;
        this.settings = settings;
        this.windfalls = windfalls;
    }

    /**
     * Runs day {@code day}; returns the number of caravans that set off. Kindred and friendly villages
     * marry their lonely and their houses of standing to each other after the trading ({@link Intermarriage}).
     */
    public int run(VillageNetwork network, NavigableMap<VillageId, Village> villages, long day) {
        deliver(network, villages, caravan -> caravan.arrivalDay() <= day);
        network.keepOnly(villages.keySet());
        network.fade(day, settings.affinityDecayDays());
        int sent = trade(network, villages, day, village -> true);
        Intermarriage.run(network, villages, settings, day);
        return sent;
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
                    if (befriends) {
                        windfalls(network, villages, caravan);
                    }
                }, () -> Optional.ofNullable(villages.get(caravan.from()))
                        .ifPresent(home -> caravan.goods().forEach(home.stockpile()::deposit)));
    }

    /**
     * The trip may have won a lot on the way, in either direction (R1.27): one independent draw for
     * the destination and one for the home village, the sender, whose lot "comes back" with the
     * caravan. Rare but regular (R1.28), within the week's budgets and the stock ceiling (R1.29).
     */
    private void windfalls(VillageNetwork network, NavigableMap<VillageId, Village> villages, Caravan caravan) {
        if (windfalls.entries().isEmpty()) {
            return;
        }
        var link = Link.between(caravan.from(), caravan.to());
        long day = caravan.arrivalDay();
        var log = network.windfalls();
        log.roll(day);
        int bonus = routeBonus(network, villages, link);
        for (boolean outbound : new boolean[] {true, false}) {
            var receiver = villages.get(outbound ? caravan.to() : caravan.from());
            if (receiver == null) {
                continue;
            }
            var leg = new WindfallLog.Leg(link, outbound);
            long since = day - log.since(leg, day);
            var random = SimRandom.seeded(link.first().value().getMostSignificantBits() * 31
                            + link.second().value().getLeastSignificantBits())
                    .fork(day).fork(outbound ? 1 : 0);
            if (random.nextDouble() >= windfalls.chance(since, bonus)
                    || log.villageCount(receiver.id()) >= windfalls.villagePerWeek()
                    || log.networkCount() >= windfalls.networkBudget(villages.size())) {
                continue;
            }
            var prize = pick(random);
            long drawn = prize.min() + random.nextInt(prize.max() - prize.min() + 1);
            var sender = villages.get(caravan.from());
            if (outbound && market != null && sender != null && market.priced(prize.good())) {
                absorb(receiver, sender, prize.good(), drawn, day);
                log.won(leg, day, receiver.id());
                continue;
            }
            long amount = Math.min(drawn, windfalls.stockCap() - receiver.stockpile().amount(prize.good()));
            if (amount > 0) {
                receiver.stockpile().deposit(prize.good(), amount);
                receiver.life().chronicle().record(day, WINDFALL, amount);
                log.won(leg, day, receiver.id());
            }
        }
    }

    public static final String WINDFALL = "caravan_windfall";
    /** Chronicle key of a lot the destination did not buy that came back with the caravan (R1.30). */
    /** What villages pay in (the emeralds of their treasury). */
    private static final ResourceId CURRENCY = ResourceId.parse("emerald");
    public static final String WINDFALL_RETURNED = "caravan_lot_returned";

    /**
     * The sender's lot reaches the destination: it buys what it wants and can pay (the sender is
     * paid from its treasury), and the rest comes back to the sender, within the stock ceiling, so
     * the sender may hold the return trip's own windfall on top of it. Nothing bounces again: the
     * price falls with the stock and the target stock is a ceiling on what the destination buys.
     */
    private void absorb(Village destination, Village sender, ResourceId good, long lot, long day) {
        var bought = market.offer(destination, good, lot);
        long room = Math.max(0, windfalls.stockCap() - destination.stockpile().amount(good));
        long units = Math.min(bought.units(), room);
        long paid = units == bought.units() ? bought.emeralds() : market.value(destination, good, units);
        if (units > 0) {
            destination.stockpile().withdrawUpTo(CURRENCY, paid);
            sender.stockpile().deposit(CURRENCY, paid);
            destination.stockpile().deposit(good, units);
            destination.life().chronicle().record(day, WINDFALL, units);
        }
        long back = Math.min(lot - units, Math.max(0, windfalls.stockCap() - sender.stockpile().amount(good)));
        if (back > 0) {
            sender.stockpile().deposit(good, back);
            sender.life().chronicle().record(day, WINDFALL_RETURNED, back);
        }
    }

    /** Percent added to the chance by the road, the affinity and the distance of the route. */
    private int routeBonus(VillageNetwork network, NavigableMap<VillageId, Village> villages, Link link) {
        int bonus = network.road(link).isPresent() ? windfalls.roadBonusPercent() : 0;
        bonus += network.affinity(link) / 10 * windfalls.affinityBonusPercent();
        var first = villages.get(link.first());
        var second = villages.get(link.second());
        if (first != null && second != null) {
            double distance = Math.sqrt(first.site().center().horizontalDistanceSquared(second.site().center()));
            bonus += (int) (distance / 100) * windfalls.distanceBonusPercentPer100();
        }
        return bonus;
    }

    private Windfalls.Entry pick(SimRandom random) {
        int roll = random.nextInt(windfalls.totalWeight());
        for (var entry : windfalls.entries()) {
            roll -= entry.weight();
            if (roll < 0) {
                return entry;
            }
        }
        return windfalls.entries().get(windfalls.entries().size() - 1);
    }
}
