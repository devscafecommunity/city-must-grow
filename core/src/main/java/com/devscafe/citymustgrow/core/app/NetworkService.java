package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.network.Caravan;
import com.devscafe.citymustgrow.core.network.NetworkDay;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.network.NetworkStore;
import com.devscafe.citymustgrow.core.network.Windfalls;
import com.devscafe.citymustgrow.core.network.TradeNeeds;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Use case: run the village network of a dimension, one game day at a time, in lockstep with
 * the villages.
 *
 * <p>Before trading on day {@code d}, every village is simulated up to the end of that day, so
 * goods always move between the same states no matter how the time arrived: one call after 20 days
 * equals 20 daily calls (online play equals offline catch-up). {@link SimulationService} keeps
 * advancing villages between network days; both use the same idempotent
 * {@link VillageSimulator#advanceTo}. Like the simulation, catch-up is capped and the excess skipped.
 */
public final class NetworkService {

    private final VillageRepository repository;
    private final NetworkStore store;
    private final GameClock clock;
    private final Supplier<VillageSimulator> simulator;
    private final Supplier<Economy> economy;
    private final Supplier<NetworkSettings> settings;
    private final Consumer<Village> syncFromWorld;
    private final BiFunction<Village, ResourceId, Long> works;
    private Supplier<Windfalls> windfalls = () -> Windfalls.NONE;
    private Supplier<com.devscafe.citymustgrow.core.trade.Market> market = () -> null;

    /**
     * @param economy       asked on every advance so reloaded data packs (foods, jobs) take effect
     * @param syncFromWorld applied to a village before it is simulated, as {@link SimulationService} does
     */
    public NetworkService(VillageRepository repository, NetworkStore store, GameClock clock,
                          Supplier<VillageSimulator> simulator, Supplier<Economy> economy, NetworkSettings settings,
                          Consumer<Village> syncFromWorld) {
        this(repository, store, clock, simulator, economy, () -> settings, syncFromWorld, (village, material) -> 0L);
    }

    /**
     * @param settings asked on every use, so a reloaded data pack ({@code citymustgrow/network}) takes effect
     * @param works    units of a material each village's next building still lacks (asked for, kept)
     */
    public NetworkService(VillageRepository repository, NetworkStore store, GameClock clock,
                          Supplier<VillageSimulator> simulator, Supplier<Economy> economy,
                          Supplier<NetworkSettings> settings, Consumer<Village> syncFromWorld,
                          BiFunction<Village, ResourceId, Long> works) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.store = Objects.requireNonNull(store, "store");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.simulator = Objects.requireNonNull(simulator, "simulator");
        this.economy = Objects.requireNonNull(economy, "economy");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.syncFromWorld = Objects.requireNonNull(syncFromWorld, "syncFromWorld");
        this.works = Objects.requireNonNull(works, "works");
    }

    /** The market the destination buys windfall lots with (R1.30); {@code null} from it means a gift. */
    public NetworkService withMarket(Supplier<com.devscafe.citymustgrow.core.trade.Market> prices) {
        this.market = Objects.requireNonNull(prices, "prices");
        return this;
    }

    /** Caravans may bring windfalls from these tables (asked on every use, so a reloaded data pack takes effect). */
    public NetworkService withWindfalls(Supplier<Windfalls> tables) {
        this.windfalls = Objects.requireNonNull(tables, "tables");
        return this;
    }

    /**
     * A caravan on the road reached its destination ahead of its day (it was walked there for real):
     * it is delivered now. False if it was no longer on the road.
     */
    public boolean deliverNow(Caravan caravan) {
        var villages = repository.all();
        int arrived = day().deliver(store.network(), villages(villages), caravan::equals);
        villages.forEach(repository::save);
        store.changed();
        return arrived > 0;
    }

    /** A caravan on the road was attacked and robbed ({@link NetworkDay#rob}); returns the goods lost. */
    public Map<ResourceId, Long> rob(Caravan caravan) {
        var villages = repository.all();
        var lost = day().rob(store.network(), villages(villages), caravan);
        villages.forEach(repository::save);
        store.changed();
        return lost;
    }

    public NetworkSettings settings() {
        return settings.get();
    }

    /** Runs every network day that has ended; returns how many were run (skipped days excluded). */
    public int advance() {
        var network = store.network();
        long today = GameTime.day(clock.gameTime());
        if (!network.started()) {
            network.startAt(today);
            store.changed();
            return 0;
        }
        long pending = today - network.nextDay();
        if (pending <= 0) {
            return 0;
        }
        network.skipTo(network.nextDay() + Math.max(0, pending - settings.get().maxCatchUpDays()));
        var day = day();
        int run = 0;
        while (network.nextDay() < today) {
            runDay(network, day, network.nextDay());
            run++;
        }
        store.changed();
        return run;
    }

    /**
     * Sends {@code sender}'s spare goods to its neighbours right now, as if its trading day had
     * come; the network clock does not move. Returns the number of caravans that set off.
     */
    public int tradeNow(VillageId sender) {
        var network = store.network();
        long today = GameTime.day(clock.gameTime());
        if (!network.started()) {
            network.startAt(today);
        }
        int sent = day().trade(network, villages(repository.all()), Math.max(today, network.nextDay()), sender::equals);
        repository.all().forEach(repository::save);
        store.changed();
        return sent;
    }

    /** Makes every caravan to or from {@code village} arrive now (an operator's shortcut). */
    public int arriveNow(VillageId village) {
        var villages = repository.all();
        int arrived = day().deliver(store.network(), villages(villages), caravan -> caravan.involves(village));
        villages.forEach(repository::save);
        store.changed();
        return arrived;
    }

    private void runDay(VillageNetwork network, NetworkDay day, long dayNumber) {
        var villages = repository.all();
        villages.forEach(village -> {
            syncFromWorld.accept(village);
            simulator.get().advanceTo(village, (dayNumber + 1) * GameTime.TICKS_PER_DAY);
        });
        day.run(network, villages(villages), dayNumber);
        villages.forEach(repository::save);
        network.skipTo(dayNumber + 1);
    }

    private NetworkDay day() {
        var current = settings.get();
        return new NetworkDay(TradeNeeds.of(economy.get(), current, works), current, windfalls.get(),
                Optional.ofNullable(market.get()).<com.devscafe.citymustgrow.core.network.Absorption>map(MarketAbsorption::new).orElse(null));
    }

    private static NavigableMap<VillageId, Village> villages(List<Village> villages) {
        var byId = new TreeMap<VillageId, Village>();
        villages.forEach(village -> byId.put(village.id(), village));
        return byId;
    }
}
