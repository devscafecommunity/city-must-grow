package com.devscafe.citymustgrow.common.order;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.content.ContentHolder;
import com.devscafe.citymustgrow.common.network.NetworkRuntime;
import com.devscafe.citymustgrow.core.economy.ItemGroups;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.order.MaterialOrder;
import com.devscafe.citymustgrow.core.order.MaterialOrders;
import com.devscafe.citymustgrow.core.order.OrderBook;
import com.devscafe.citymustgrow.core.order.OrderSettings;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.server.level.ServerLevel;

/**
 * Material orders in one dimension (decision village-progression §15): once a day every village
 * that has weighed its next building looks at what it lacks and may order it from a travelling
 * merchant ({@link MaterialOrders}); orders whose day has come reach the village's stock, or
 * earlier, when the merchant's caravan is walked in ({@link MerchantWalkers}).
 *
 * <p>What a village wants is the bill of the building it wants most, worked out each day whatever
 * holds the building back (the playtest's village was mostly held by the night's threats or by
 * having no cartographer, so its decisions seldom said it could not pay).
 */
public final class LevelOrders {

    /** The job runs every second: the merchants walk; a village weighs its order once a day, once it knows what it wants. */
    public static final long STEP_TICKS = 20;

    private final VillageRepository villages;
    private final OrdersSavedData data;
    private final Function<Village, Map<MaterialKey, Long>> wanted;
    private final Function<VillageId, Map<ResourceId, Long>> onTheWay;
    private final Supplier<Market> market;
    private final Supplier<OrderSettings> settings;
    private final ItemGroups groups;
    private final LongSupplier today;
    private Optional<MerchantWalkers> walkers = Optional.empty();

    /**
     * @param wanted   what the building each village wants most costs it ({@link LevelGrowth#nextBill})
     * @param onTheWay goods the network's caravans already bring the village
     * @param market   the market in force (null until the prices load)
     * @param settings the server config's {@code orders}, asked every day
     * @param today    the game day
     */
    public LevelOrders(VillageRepository villages, OrdersSavedData data,
                       Function<Village, Map<MaterialKey, Long>> wanted,
                       Function<VillageId, Map<ResourceId, Long>> onTheWay, Supplier<Market> market,
                       Supplier<OrderSettings> settings, ItemGroups groups, LongSupplier today) {
        this.villages = Objects.requireNonNull(villages, "villages");
        this.data = Objects.requireNonNull(data, "data");
        this.wanted = Objects.requireNonNull(wanted, "wanted");
        this.onTheWay = Objects.requireNonNull(onTheWay, "onTheWay");
        this.market = Objects.requireNonNull(market, "market");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.groups = Objects.requireNonNull(groups, "groups");
        this.today = Objects.requireNonNull(today, "today");
    }

    /** The merchants' caravans are walked in where their villages are loaded. */
    public LevelOrders walkedBy(MerchantWalkers merchants) {
        this.walkers = Optional.of(merchants);
        return this;
    }

    /**
     * Orders as a server runs them: what each village wants is the bill of the building it wants most
     * ({@link LevelGrowth#nextBill}), what the network's caravans bring is on the way, the
     * market is the data pack's, and the merchants come along the village's roads.
     */
    public static LevelOrders create(ServerLevel level, VillageRepository villages, LevelGrowth growth, NetworkRuntime network,
                                     ContentHolder content, Supplier<OrderSettings> settings, Personas personas) {
        Function<VillageId, Map<ResourceId, Long>> onTheWay = village -> {
            var goods = new TreeMap<ResourceId, Long>();
            network.network().caravans().stream()
                    .filter(caravan -> caravan.to().equals(village))
                    .forEach(caravan -> caravan.goods().forEach((good, units) -> goods.merge(good, units, Long::sum)));
            return goods;
        };
        Function<VillageId, List<Position>> roads = village -> network.network().roads().entrySet().stream()
                .filter(road -> road.getKey().involves(village))
                .flatMap(road -> road.getValue().columns().stream())
                .map(column -> new Position(column.x(), 0, column.z()))
                .toList();
        return new LevelOrders(villages, level.getDataStorage().computeIfAbsent(OrdersSavedData.TYPE), growth::nextBill, onTheWay,
                content.market(), settings, new LevelItemGroups(), () -> GameTime.day(level.getGameTime()))
                .walkedBy(new MerchantWalkers(level, villages, personas, roads, MerchantWalkers.SPAWN_DISTANCE));
    }

    /** Scheduler job: due orders arrive, villages weigh the day's orders, the merchants walk. */
    public void step() {
        long day = today.getAsLong();
        deliver(order -> order.arrivalDay() <= day, day);
        villages.all().forEach(village -> weigh(village, day, false)); // each village at most once a day (the rule says)
        walkers.ifPresent(merchants -> merchants.step(book().orders(), day, this::deliverNow));
    }

    /** Debug: the village weighs an order now, without waiting for its patience or tomorrow. */
    public Optional<MaterialOrder> force(Village village) {
        return weigh(village, today.getAsLong(), true);
    }

    /** Debug: every order on its way to the village arrives now. Returns how many arrived. */
    public int arriveNow(VillageId village) {
        return deliver(order -> order.village().equals(village), today.getAsLong());
    }

    /** A merchant's caravan reached its village ahead of its day: its order is delivered now. */
    public boolean deliverNow(MaterialOrder order) {
        return deliver(order::equals, today.getAsLong()) > 0;
    }

    /** The orders on their way to {@code village}. */
    public List<MaterialOrder> open(VillageId village) {
        return book().of(village);
    }

    /** The village is gone: its account is closed, its orders lost. */
    public void forget(VillageId village) {
        book().forget(village);
        data.setDirty();
    }

    public OrderBook book() {
        return data.book();
    }

    /**
     * How an order reads in the debug and the log, its day counted as {@code debug villages} counts
     * them: {@code 3 coal, 76 cobblestone, arriving day 15 (24 emeralds)}.
     */
    public static String describe(MaterialOrder order) {
        return order.goods().entrySet().stream()
                .map(good -> good.getValue() + " " + good.getKey().path())
                .collect(Collectors.joining(", ", "", ", arriving day %d (%d emeralds)".formatted(order.arrivalDay(),
                        order.emeralds())));
    }

    private Optional<MaterialOrder> weigh(Village village, long day, boolean forced) {
        var prices = market.get();
        // Weighed once a day: what it wants is only worked out when the day's look is due.
        if (prices == null || !settings.get().enabled() || (!forced && book().account(village.id()).lastDay() >= day)) {
            return Optional.empty();
        }
        var cost = wanted.apply(village);
        var rule = new MaterialOrders(prices, groups, settings.get());
        var before = book().account(village.id());
        var order = forced ? rule.force(book(), village, cost, onTheWay.apply(village.id()), day)
                : rule.run(book(), village, cost, onTheWay.apply(village.id()), day);
        order.ifPresent(placed -> {
            villages.save(village);
            CityMustGrow.LOG.info("{} orders {} from a travelling merchant", village.name(), describe(placed));
        });
        if (order.isPresent() || !before.equals(book().account(village.id()))) {
            data.setDirty();
        }
        return order;
    }

    private int deliver(Predicate<MaterialOrder> due, long day) {
        if (book().orders().stream().noneMatch(due)) {
            return 0;
        }
        var byId = new TreeMap<VillageId, Village>();
        villages.all().forEach(village -> byId.put(village.id(), village));
        var arriving = book().orders().stream().filter(due).toList();
        int delivered = MaterialOrders.deliver(book(), byId, day, due);
        arriving.forEach(order -> Optional.ofNullable(byId.get(order.village())).ifPresent(village -> {
            villages.save(village);
            CityMustGrow.LOG.info("A merchant's caravan brings {} {}", village.name(), describe(order));
        }));
        data.setDirty();
        return delivered;
    }
}
