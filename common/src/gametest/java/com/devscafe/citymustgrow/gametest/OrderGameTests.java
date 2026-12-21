package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.order.LevelOrders;
import com.devscafe.citymustgrow.common.order.MerchantWalkers;
import com.devscafe.citymustgrow.common.order.OrdersSavedData;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.VillageGrowth;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.order.MaterialOrder;
import com.devscafe.citymustgrow.core.order.OrderSettings;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.MarketTerms;
import com.devscafe.citymustgrow.core.trade.PriceList;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;

/**
 * Material orders (decision village-progression §15). The playtest's village had 486 emeralds and
 * stood still for good: every building wanted stone and coal, and on a superflat world there is
 * none to gather. Here a desert town on a floor of grass, with logs and emeralds but no stone nor
 * coal, cannot start anything; it watches for its days of patience, orders the stone with its
 * emeralds, and starts building once the merchant's caravan brings it. The operator's commands
 * place and bring an order at once; the merchant's caravan walks in and delivers ahead of its day.
 */
final class OrderGameTests {

    private static final BlockPos CENTER = new BlockPos(12, 1, 12);
    private static final int ROOF = 12;
    private static final LotPlanner.Settings SETTINGS = new LotPlanner.Settings(8, 3, 1, 2, 1);
    private static final int CROWD = 50;
    private static final ResourceId COBBLE = ResourceId.parse("cobblestone");
    private static final ResourceId EMERALD = Market.CURRENCY;
    private static final ResourceId OAK = ResourceId.parse("oak_log");
    /** The shipped prices of what a desert town builds with. */
    private static final Market MARKET = new Market(new PriceList(List.of(
            new TradeGood(COBBLE, 0.03, 256, 16), new TradeGood(ResourceId.parse("coal"), 0.067, 128, 8),
            new TradeGood(OAK, 0.1, 128, 8))), MarketTerms.DEFAULT);

    private OrderGameTests() {
    }

    static void aVillageWithNoStoneAboutOrdersItWithItsEmeraldsAndBuilds(GameTestHelper helper) {
        prepareGround(helper);
        var village = foundTown(helper, "Vale Sem Pedra");
        // As in the playtest, the nights' threats hold its works back while it waits: its decisions then
        // never say it cannot pay, and still it knows what it wants and orders it.
        var calm = new java.util.concurrent.atomic.AtomicBoolean(false);
        var growth = growth(helper).limitedBy(target -> calm.get(), () -> 0, () -> 8);
        growth.countHomes(village);
        var day = new AtomicLong(GameTime.day(helper.getLevel().getGameTime()));
        // Only this town: the other tests' villages share the repository.
        var orders = new LevelOrders(villages(helper), new OrdersSavedData(),
                target -> target.id().equals(village.id()) ? growth.nextBill(target) : Map.of(),
                id -> Map.of(), () -> MARKET, () -> OrderSettings.DEFAULT, new LevelItemGroups(), day::get);
        long emeralds = village.stockpile().amount(EMERALD);

        var stalled = growth.decide(village);
        boolean wantsStone = growth.nextBill(village).getOrDefault(MaterialKey.parse("minecraft:cobblestone"), 0L) > 0;
        orders.step(); // the first day it lacks the stone: it watches
        day.addAndGet(OrderSettings.DEFAULT.patienceDays());
        orders.step();
        var placed = orders.open(village.id());
        long paid = emeralds - village.stockpile().amount(EMERALD);
        day.set(placed.stream().mapToLong(MaterialOrder::arrivalDay).max().orElse(day.get()));
        orders.step();
        long cobble = village.stockpile().amount(COBBLE);
        calm.set(true);
        var after = growth.decide(village);

        village.construction().ifPresent(started -> village.finishConstruction());
        villages(helper).remove(village.id());
        helper.assertTrue(stalled.stream().noneMatch(attempt -> attempt.outcome() == Outcome.STARTED) && wantsStone,
                "with no stone the town should start nothing and want stone, got " + stalled + " wanting "
                        + growth.nextBill(village));
        helper.assertTrue(placed.size() == 1 && placed.getFirst().goods().getOrDefault(COBBLE, 0L) > 0,
                "after its days of patience the town should order stone, got " + placed);
        helper.assertTrue(paid == placed.getFirst().emeralds() && paid > 0 && village.stockpile().amount(EMERALD)
                >= OrderSettings.DEFAULT.reserveEmeralds(), "it pays the order with its emeralds and keeps a reserve: paid " + paid);
        helper.assertTrue(cobble == placed.getFirst().goods().get(COBBLE) && orders.open(village.id()).isEmpty(),
                "the caravan brings the stone on its day: " + cobble + " in stock, still on the road " + orders.open(village.id()));
        helper.assertTrue(started(after), "with the stone it ordered the town builds again, got " + after);
        helper.succeed();
    }

    static void debugCommandsPlaceAndBringAVillagesOrder(GameTestHelper helper) {
        prepareGround(helper);
        var village = foundTown(helper, "Vale Encomendado");
        var dimension = CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(helper.getLevel().dimension())
                .orElseThrow();
        var at = helper.absolutePos(CENTER);

        int placed = executeAt(helper, at, "citymustgrow debug orders place");
        var open = dimension.orders().open(village.id());
        int shown = executeAt(helper, at, "citymustgrow debug orders");
        int explained = executeAt(helper, at, "citymustgrow debug grow why");
        int arrived = executeAt(helper, at, "citymustgrow debug orders arrive");
        long cobble = village.stockpile().amount(COBBLE);

        dimension.orders().forget(village.id());
        village.construction().ifPresent(started -> village.finishConstruction());
        villages(helper).remove(village.id());
        helper.assertTrue(placed == 1 && open.size() == 1 && open.getFirst().goods().getOrDefault(COBBLE, 0L) > 0,
                "debug orders place should order the stone the town lacks at once, got " + placed + " " + open);
        helper.assertTrue(shown == 1 && explained >= 0, "debug orders shows the order on the road, got " + shown);
        helper.assertTrue(arrived == 1 && cobble >= open.getFirst().goods().get(COBBLE),
                "debug orders arrive brings it now: " + cobble + " cobblestone");
        helper.succeed();
    }

    static void aMerchantsCaravanWalksInAndDeliversAheadOfItsDay(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 0, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        // The box's barrier roof is ground to a heightmap: open it, or the merchant comes in over it.
        BlockPos.betweenClosed(new BlockPos(0, 8, 0), new BlockPos(47, 8, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        var level = helper.getLevel();
        var center = new BlockPos(24, 1, 24);
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes("Vale Da Caravana".getBytes(StandardCharsets.UTF_8))),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(center)), Landscape.PLAINS), "Vale Da Caravana",
                level.getSeed(), level.getGameTime());
        village.growPopulation(8);
        village.stockpile().deposit(EMERALD, 300);
        villages(helper).save(village);
        GameTestSupport.garrisoned(helper, village);
        long today = GameTime.day(level.getGameTime());
        var data = new OrdersSavedData();
        var wanted = Map.of(MaterialKey.parse("minecraft:cobblestone"), 100L);
        var walkers = new MerchantWalkers(level, villages(helper), CityMustGrow.running().orElseThrow().personas(),
                id -> List.of(), 20);
        var orders = new LevelOrders(villages(helper), data, target -> target.id().equals(village.id()) ? wanted : Map.of(),
                id -> Map.of(), () -> MARKET,
                () -> new OrderSettings(true, 0, 10, 1, 32, 512, 128, 5_000, 10_000), new LevelItemGroups(), () -> today)
                .walkedBy(walkers);
        var ticks = new AtomicLong();
        var seenFrom = new AtomicLong(-1);
        helper.onEachTick(() -> {
            if (ticks.incrementAndGet() % 20 == 0) {
                orders.step();
            }
        });

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!orders.open(village.id()).isEmpty(), "the village orders its stone"))
                .thenWaitUntil(() -> {
                    var merchant = caravaneer(helper);
                    helper.assertTrue(merchant.isPresent(), "a merchant's caravan comes in");
                    var from = merchant.orElseThrow().blockPosition();
                    var to = helper.absolutePos(center);
                    seenFrom.set(Math.round(Math.sqrt(Math.pow(from.getX() - to.getX(), 2) + Math.pow(from.getZ() - to.getZ(), 2))));
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(village.stockpile().amount(COBBLE) == 100, "the stone reaches the village");
                    helper.assertTrue(orders.open(village.id()).isEmpty(), "the order is off the road");
                    helper.assertTrue(GameTime.day(level.getGameTime()) == today, "walked for real, it arrives before its day");
                    helper.assertTrue(caravaneer(helper).isEmpty() && walkers.walking() == 0, "the merchant goes into the village");
                    helper.assertTrue(seenFrom.get() >= 15, "it came in from the edge, walking: first seen "
                            + seenFrom.get() + " blocks out");
                })
                .thenExecute(() -> {
                    villages(helper).remove(village.id());
                    BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 1, 47))
                            .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
                })
                .thenSucceed();
    }

    private static Optional<Actor> caravaneer(GameTestHelper helper) {
        return helper.getEntities(ActorType.get(), new BlockPos(24, 1, 24), 32).stream()
                .filter(actor -> actor.persona().filter(ResourceId.parse("citymustgrow:caravaneer")::equals).isPresent())
                .filter(Entity::isAlive)
                .findFirst();
    }

    private static boolean started(List<VillageGrowth.Attempt> attempts) {
        return attempts.stream().anyMatch(attempt -> attempt.outcome() == Outcome.STARTED);
    }

    private static void prepareGround(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    /** A crowded desert town with logs and emeralds but not a stone nor a lump of coal. */
    private static Village foundTown(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.DESERT), name, level.getSeed(),
                level.getGameTime());
        village.raiseLevel(VillageLevel.TOWN);
        village.growPopulation(CROWD);
        village.stockpile().deposit(OAK, 300);
        village.stockpile().deposit(EMERALD, 486);
        villages(helper).save(village);
        GameTestSupport.garrisoned(helper, village);
        return village;
    }

    private static LevelGrowth growth(GameTestHelper helper) {
        var level = helper.getLevel();
        var content = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> {
            throw helper.assertionException(Component.literal("shipped content problem: " + problem));
        });
        return new LevelGrowth(level, villages(helper), new TemplateBlueprints(level.getServer()), () -> content,
                new LotPlanner(SETTINGS));
    }
}
