package com.devscafe.citymustgrow.gametest;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.trade.LevelMerchants;
import com.devscafe.citymustgrow.common.trade.Markets;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.MarketService;
import com.devscafe.citymustgrow.core.trade.OrderLimiter;
import com.devscafe.citymustgrow.core.trade.TradeRecord;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.MarketOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * The village market, driven like a connected (fake) player would: sneak-using a job site block
 * (a stall) or a villager opens it, orders sell and buy in bulk against the village stock and
 * treasury, and no order of any kind, however malformed, creates or loses goods.
 */
final class MarketGameTests {

    private static final BlockPos CENTER = new BlockPos(8, 1, 5);
    private static final BlockPos STALL = new BlockPos(9, 1, 6);
    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId EMERALD = ResourceId.parse("emerald");
    private static final int TREASURY = 500;

    private MarketGameTests() {
    }

    static void playersTradeInBulkWithTheVillage(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Grande");
        fixture.village.stockpile().deposit(BREAD, 400);
        fixture.give(Items.IRON_INGOT, 640);
        var heirloom = new ItemStack(Items.IRON_INGOT);
        heirloom.set(DataComponents.CUSTOM_NAME, Component.literal("Grandpa's ingot"));
        fixture.player.getInventory().add(heirloom);
        helper.setBlock(STALL, Blocks.COMPOSTER);

        fixture.useStall(false);
        helper.assertTrue(fixture.offer().isEmpty(), "a plain use of a stall keeps vanilla behaviour, no market");
        fixture.useStall(true);
        var offer = fixture.offer().orElseThrow(() -> helper.assertionException(
                Component.literal("sneak-using a composter (a farmer's stall) should open the market")));
        helper.assertTrue(offer.stall().equals("minecraft:farmer"), "the composter is the farmer's stall, got " + offer.stall());
        helper.assertTrue(offer.goods().getFirst().featured() && offer.goods().stream()
                        .filter(MarketOffer.Good::featured).anyMatch(good -> good.item().equals("minecraft:bread")),
                "the farmer's goods come first: " + offer.goods().stream().limit(3).toList());
        var bread = good(offer, "minecraft:bread");
        var iron = good(offer, "minecraft:iron_ingot");
        var diamond = good(offer, "minecraft:diamond");
        helper.assertTrue(bread.interest() == MarketOffer.Interest.FOOD && bread.standingPercent() > 100,
                "food is always wanted (green) and earns more reputation: " + bread);
        helper.assertTrue(iron.interest() == MarketOffer.Interest.RARE && diamond.interest() == MarketOffer.Interest.RARE
                        && diamond.standingPercent() == 300 && iron.standingPercent() < diamond.standingPercent(),
                "rare goods (blue) earn more the rarer they are: " + iron + " " + diamond);
        helper.assertTrue(offer.goods().indexOf(bread) < offer.goods().indexOf(iron),
                "food is shown before rare goods");

        fixture.order("minecraft:iron_ingot", true, 0); // sell all
        long paid = fixture.count(Items.EMERALD);
        helper.assertTrue(fixture.count(Items.IRON_INGOT) == 1, "all 640 plain iron should be sold, the named one kept");
        helper.assertTrue(fixture.stock(IRON) == 640, "sold iron should join the stock, stock is " + fixture.stock(IRON));
        helper.assertTrue(paid > 0 && fixture.stock(EMERALD) == TREASURY - paid,
                "the player gets what the treasury paid: player " + paid + ", treasury " + fixture.stock(EMERALD));

        fixture.order("minecraft:bread", false, 1); // buy a stack
        long spent = paid - fixture.count(Items.EMERALD);
        helper.assertTrue(fixture.count(Items.BREAD) == 64 && fixture.stock(BREAD) == 400 - 64,
                "a bought stack leaves the stock, player has " + fixture.count(Items.BREAD));
        helper.assertTrue(spent > 0 && fixture.stock(EMERALD) == TREASURY - paid + spent, "the price goes to the treasury");
        var after = fixture.offer().orElseThrow();
        helper.assertTrue(after.purse() == fixture.count(Items.EMERALD) && after.treasury() == fixture.stock(EMERALD),
                "the screen shows the purse and treasury as they now are");

        fixture.close();
        helper.succeed();
    }

    private static MarketOffer.Good good(MarketOffer offer, String item) {
        return offer.goods().stream().filter(good -> good.item().equals(item)).findFirst().orElseThrow();
    }

    /**
     * Only plain goods trade (R4.1): damaged, named, enchanted or container-with-contents stacks of
     * the very item being sold are refused and stay in the inventory, untouched.
     */
    static void onlyPlainItemsAreTraded(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Limpa");
        var named = new ItemStack(Items.IRON_INGOT, 5);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Special"));
        var damaged = new ItemStack(Items.IRON_SWORD);
        damaged.setDamageValue(10);
        var enchanted = new ItemStack(Items.DIAMOND, 3);
        enchanted.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        var shulker = new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents
                .fromItems(List.of(new ItemStack(Items.DIAMOND, 10))));
        for (var stack : List.of(named, damaged, enchanted, shulker)) {
            fixture.player.getInventory().add(stack);
        }
        fixture.openMarket();
        long emeralds = fixture.count(Items.EMERALD);
        long treasury = fixture.stock(EMERALD);

        for (var item : List.of("minecraft:iron_ingot", "minecraft:iron_sword", "minecraft:diamond",
                "minecraft:shulker_box")) {
            fixture.order(item, true, 0);
            fixture.order(item, true, 3);
        }

        helper.assertTrue(fixture.count(Items.IRON_INGOT) == 5 && fixture.count(Items.IRON_SWORD) == 1
                        && fixture.count(Items.DIAMOND) == 3 && fixture.count(Items.SHULKER_BOX) == 1,
                "non-plain stacks must stay with the player");
        helper.assertTrue(fixture.count(Items.EMERALD) == emeralds && fixture.stock(EMERALD) == treasury
                        && fixture.stock(IRON) == 0 && fixture.stock(ResourceId.parse("diamond")) == 0,
                "nothing may change hands for non-plain stacks");
        fixture.close();
        helper.succeed();
    }

    /** With no room left, buying and selling are refused and nothing is dropped on the ground (R4.5). */
    static void aFullInventoryRefusesTheTradeInsteadOfDroppingItems(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Cheia");
        fixture.village.stockpile().deposit(BREAD, 600);
        fixture.give(Items.EMERALD, 64);
        fixture.openMarket();
        var inventory = fixture.player.getInventory();
        for (int slot = 0; slot < inventory.getNonEquipmentItems().size(); slot++) {
            if (inventory.getNonEquipmentItems().get(slot).isEmpty()) {
                var filler = new ItemStack(Items.STICK);
                filler.set(DataComponents.CUSTOM_NAME, Component.literal("filler"));
                inventory.setItem(slot, filler);
            }
        }
        long emeralds = fixture.count(Items.EMERALD);
        long bread = fixture.stock(BREAD);

        fixture.order("minecraft:bread", false, 1);

        helper.assertTrue(fixture.count(Items.BREAD) == 0 && fixture.count(Items.EMERALD) == emeralds
                        && fixture.stock(BREAD) == bread,
                "a full inventory must refuse the purchase and leave stock and emeralds alone");
        helper.assertTrue(helper.getEntities(net.minecraft.world.entity.EntityType.ITEM).isEmpty(),
                "nothing may be dropped on the ground");
        fixture.close();
        helper.succeed();
    }

    /** More orders than the click-rate limit allows within a second are refused, and nothing moves. */
    static void marketOrdersAreRateLimited(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Calma");
        Fixture.markets(helper).limitOrders(new OrderLimiter.Rate(2, 20));
        fixture.village.stockpile().deposit(BREAD, 600);
        fixture.give(Items.EMERALD, 64);
        fixture.openMarket();

        for (int i = 0; i < 5; i++) {
            fixture.order("minecraft:bread", false, 1);
        }

        helper.assertTrue(fixture.count(Items.BREAD) == 128,
                "only the first two orders go through, bread is " + fixture.count(Items.BREAD));
        fixture.close();
        Fixture.markets(helper).limitOrders(OrderLimiter.DEFAULT);
        helper.succeed();
    }

    static void marketOrdersNeverCreateItems(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Segura");
        fixture.village.stockpile().deposit(BREAD, 300);
        fixture.give(Items.IRON_INGOT, 100);
        fixture.give(Items.EMERALD, 50);
        long ironTotal = fixture.count(Items.IRON_INGOT) + fixture.stock(IRON);
        long breadTotal = fixture.count(Items.BREAD) + fixture.stock(BREAD);
        long emeraldTotal = fixture.count(Items.EMERALD) + fixture.stock(EMERALD);

        fixture.order("minecraft:bread", false, 1);
        helper.assertTrue(fixture.count(Items.BREAD) == 0, "no market open: an order must do nothing");
        fixture.openMarket();
        for (var item : List.of("minecraft:iron_ingot", "minecraft:bread", "minecraft:emerald", "minecraft:diamond",
                "nope:nothing", "::", "", "Minecraft:IRON", "minecraft:air")) {
            for (int stacks : new int[] {Integer.MIN_VALUE, -1, 0, 1, 2, 11, 1000, Integer.MAX_VALUE}) {
                fixture.order(item, true, stacks);
                fixture.order(item, false, stacks);
            }
        }
        helper.assertTrue(fixture.count(Items.IRON_INGOT) + fixture.stock(IRON) == ironTotal, "iron must be conserved");
        helper.assertTrue(fixture.count(Items.BREAD) + fixture.stock(BREAD) == breadTotal, "bread must be conserved");
        helper.assertTrue(fixture.count(Items.EMERALD) + fixture.stock(EMERALD) == emeraldTotal, "emeralds must be conserved");

        var markets = Fixture.markets(helper);
        markets.onClose(fixture.player);
        long bread = fixture.count(Items.BREAD);
        fixture.order("minecraft:bread", false, 1);
        helper.assertTrue(fixture.count(Items.BREAD) == bread, "a closed market must not trade");

        fixture.openMarket();
        fixture.player.snapTo(fixture.player.getX() + 40, fixture.player.getY(), fixture.player.getZ());
        fixture.order("minecraft:bread", false, 1);
        helper.assertTrue(fixture.count(Items.BREAD) == bread && fixture.offer().isEmpty(),
                "walking away closes the market: no trade from afar");
        fixture.close();
        helper.succeed();
    }

    /**
     * R4.10: a player carrying emeralds who takes goods from the warehouse chest pays for them, as
     * over the counter: no theft, the emeralds go to the treasury.
     */
    static void takingFromTheWarehouseWithEmeraldsPaysForTheGoods(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Honesta");
        fixture.village.stockpile().deposit(ResourceId.parse("oak_log"), 5);
        fixture.village.stockpile().deposit(IRON, 64);
        fixture.player.getInventory().add(new net.minecraft.world.item.ItemStack(Items.EMERALD, 64));
        var trader = new TraderId(fixture.player.getUUID());
        var ledger = Markets.ledger(helper.getLevel());
        long[] treasury = new long[1];

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(warehouse(helper, fixture.village)
                        .filter(chest -> slotWith(chest, Items.IRON_INGOT) >= 0).isPresent(), "the warehouse should show the iron"))
                .thenExecute(() -> {
                    treasury[0] = fixture.stock(EMERALD);
                    fixture.player.openMenu(warehouse(helper, fixture.village).orElseThrow());
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    var chest = warehouse(helper, fixture.village).orElseThrow();
                    fixture.player.getInventory().add(chest.removeItem(slotWith(chest, Items.IRON_INGOT), 8));
                })
                .thenIdle(30)
                .thenExecute(fixture.player::closeContainer)
                .thenWaitUntil(() -> {
                    long paid = 64 - fixture.count(Items.EMERALD);
                    helper.assertTrue(ledger.history(fixture.village.id()).stream()
                                    .anyMatch(trade -> trade.side() == TradeRecord.Side.BOUGHT && trade.trader().equals(trader)),
                            "the take should be on the books as a purchase");
                    helper.assertTrue(ledger.history(fixture.village.id()).stream()
                                    .noneMatch(trade -> trade.side() == TradeRecord.Side.STOLE),
                            "nothing should be stolen");
                    helper.assertTrue(paid > 0 && fixture.stock(EMERALD) == treasury[0] + paid,
                            "the player's emeralds go to the treasury, paid " + paid);
                    helper.assertTrue(fixture.count(Items.IRON_INGOT) == 8, "the player keeps the iron");
                })
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    /**
     * R4.13: five players at the same market, orders interleaved as they come: no bread and no
     * emerald is made or lost, and the stock never goes below zero.
     */
    static void severalPlayersAtOneMarketLoseNothing(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Cheia");
        fixture.village.stockpile().deposit(ResourceId.parse("bread"), 200);
        var players = new ArrayList<ServerPlayer>();
        players.add(fixture.player);
        for (int i = 1; i < 5; i++) {
            var other = GameTestSupport.connectPlayer(helper, "market-crowd-" + i);
            other.snapTo(fixture.player.getX(), fixture.player.getY(), fixture.player.getZ());
            players.add(other);
        }
        for (var player : players) {
            player.getInventory().add(new ItemStack(Items.BREAD, 64));
            player.getInventory().add(new ItemStack(Items.EMERALD, 64));
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(fixture.villager, true,
                    InteractionHand.MAIN_HAND));
            helper.assertTrue(Fixture.markets(helper).showing(player).isPresent(), "every player should have the market open");
        }
        long bread = totalOf(fixture, players, Items.BREAD, ResourceId.parse("bread"));
        long emeralds = totalOf(fixture, players, Items.EMERALD, EMERALD);
        var random = new java.util.Random(5);

        for (int order = 0; order < 150; order++) {
            var player = players.get(random.nextInt(players.size()));
            Fixture.markets(helper).onOrder(player, new MarketOrder("minecraft:bread", random.nextBoolean(), 1));
            helper.assertTrue(fixture.stock(ResourceId.parse("bread")) >= 0 && fixture.stock(EMERALD) >= 0,
                    "the stock never goes below zero");
        }

        helper.assertTrue(totalOf(fixture, players, Items.BREAD, ResourceId.parse("bread")) == bread,
                "no bread made or lost");
        helper.assertTrue(totalOf(fixture, players, Items.EMERALD, EMERALD) == emeralds, "no emerald made or lost");
        players.stream().skip(1).forEach(player -> helper.getLevel().getServer().getPlayerList().remove(player));
        fixture.close();
        helper.succeed();
    }

    private static long totalOf(Fixture fixture, List<ServerPlayer> players, Item item, ResourceId stocked) {
        long carried = players.stream().mapToLong(player -> {
            var inventory = player.getInventory();
            return IntStream.range(0, inventory.getContainerSize()).mapToObj(inventory::getItem)
                    .filter(stack -> stack.is(item)).mapToLong(ItemStack::getCount).sum();
        }).sum();
        return carried + fixture.stock(stocked);
    }

    /** R4.9: hurting a village's villager costs standing, killing its golem much more. */
    static void hurtingTheVillagesPeopleCostsStanding(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Ferida");
        var level = helper.getLevel();
        var trader = new TraderId(fixture.player.getUUID());
        var ledger = Markets.ledger(level);
        var grievances = CityMustGrow.running().orElseThrow().markets().grievances(level);
        var golem = helper.spawn(net.minecraft.world.entity.EntityType.IRON_GOLEM, new BlockPos(4, 1, 4));
        golem.setNoAi(true);
        grievances.step(); // nothing yet

        fixture.villager.hurtServer(level, level.damageSources().playerAttack(fixture.player), 1);
        grievances.step();
        grievances.step(); // the same blow counts once
        long afterBlow = ledger.standing(fixture.village.id(), trader).points();
        helper.assertTrue(afterBlow == -MarketService.HURT_PENALTY, "a blow costs " + MarketService.HURT_PENALTY + ": " + afterBlow);

        golem.hurtServer(level, level.damageSources().playerAttack(fixture.player), 1_000);
        grievances.step();
        grievances.step();
        long afterKill = ledger.standing(fixture.village.id(), trader).points();
        helper.assertTrue(afterKill == afterBlow - MarketService.KILL_PENALTY, "a killing costs " + MarketService.KILL_PENALTY
                + ": " + afterKill);
        helper.assertTrue(ledger.history(fixture.village.id()).stream()
                .filter(trade -> trade.side() == TradeRecord.Side.HARMED).count() == 2, "both are remembered");
        golem.discard();
        fixture.close();
        helper.succeed();
    }

    /**
     * Taking goods from the warehouse chest while it is open is theft: the village writes it down
     * against the player, who then cannot sell those goods back to it.
     */
    static void takingFromTheWarehouseIsTheft(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Roubada");
        fixture.village.stockpile().deposit(ResourceId.parse("oak_log"), 5);
        fixture.village.stockpile().deposit(IRON, 64);
        var trader = new TraderId(fixture.player.getUUID());
        var ledger = Markets.ledger(helper.getLevel());

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(warehouse(helper, fixture.village)
                        .filter(chest -> slotWith(chest, Items.IRON_INGOT) >= 0).isPresent(), "the warehouse should show the iron"))
                .thenExecute(() -> fixture.player.openMenu(warehouse(helper, fixture.village).orElseThrow()))
                .thenIdle(30) // seen with the chest open
                .thenExecute(() -> {
                    var chest = warehouse(helper, fixture.village).orElseThrow();
                    fixture.player.getInventory().add(chest.removeItem(slotWith(chest, Items.IRON_INGOT), 64));
                })
                .thenIdle(30)
                .thenExecute(fixture.player::closeContainer)
                .thenWaitUntil(() -> {
                    helper.assertTrue(ledger.history(fixture.village.id()).stream()
                                    .anyMatch(trade -> trade.side() == TradeRecord.Side.STOLE && trade.trader().equals(trader)),
                            "the take should be on the village's books as theft");
                    helper.assertTrue(ledger.standing(fixture.village.id(), trader).points() < 0,
                            "the thief's standing should be below zero");
                })
                .thenExecute(() -> {
                    long iron = fixture.count(Items.IRON_INGOT);
                    fixture.openMarket();
                    fixture.order("minecraft:iron_ingot", true, 0); // try to sell it back
                    helper.assertTrue(iron > 0 && fixture.count(Items.IRON_INGOT) == iron,
                            "the village must not buy stolen goods back, player has " + fixture.count(Items.IRON_INGOT));
                    helper.assertTrue(fixture.offer().isPresent(), "the market stays open after a refusal");
                    fixture.close();
                })
                .thenSucceed();
    }

    /** A built market lot gets a merchant at the stall; a plain use on it opens the village's market. */
    static void aMarketPostHasAMerchantWhoOpensTheMarket(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Posto");
        var stall = new BlockPos(12, 1, 2);
        fixture.village.plan().add(new Lot(LevelMerchants.MARKET,
                SettlementScanner.position(helper.absolutePos(new BlockPos(11, 0, 1))), 3, 3));
        villages(helper).save(fixture.village);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(merchantAt(helper, fixture.village, stall).isPresent(),
                        "the village should staff its market post"))
                .thenExecute(() -> {
                    var merchant = merchantAt(helper, fixture.village, stall).orElseThrow();
                    fixture.player.connection.handleInteract(
                            ServerboundInteractPacket.createInteractionPacket(merchant, false, InteractionHand.MAIN_HAND));
                    helper.assertTrue(fixture.offer().map(offer -> offer.stall().equals("citymustgrow:merchant")).orElse(false),
                            "a plain use on the merchant should open the market");
                    merchant.discard();
                    fixture.close();
                })
                .thenSucceed();
    }

    private static Optional<Actor> merchantAt(GameTestHelper helper, Village village, BlockPos stall) {
        return helper.getEntities(ActorType.get(), stall, 4).stream()
                .filter(actor -> actor.village().filter(village.id()::equals).isPresent())
                .filter(actor -> actor.persona().filter(LevelMerchants.MERCHANT::equals).isPresent())
                .findFirst();
    }

    private static Optional<ChestBlockEntity> warehouse(GameTestHelper helper, Village village) {
        return village.storehouse()
                .map(storehouse -> new BlockPos(storehouse.chest().x(), storehouse.chest().y(), storehouse.chest().z()))
                .map(pos -> helper.getLevel().getBlockEntity(pos))
                .filter(ChestBlockEntity.class::isInstance)
                .map(ChestBlockEntity.class::cast);
    }

    private static int slotWith(ChestBlockEntity chest, Item item) {
        return IntStream.range(0, chest.getContainerSize()).filter(slot -> chest.getItem(slot).is(item)).findFirst().orElse(-1);
    }

    /** A village with a treasury, a villager of it and a connected player standing next to them. */
    private record Fixture(GameTestHelper helper, Village village, Villager villager, ServerPlayer player) {

        static Fixture create(GameTestHelper helper, String name) {
            var level = helper.getLevel();
            BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                    .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
            var village = Village.found(new VillageId(UUID.randomUUID()),
                    VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), name,
                    level.getSeed(), level.getGameTime());
            village.stockpile().deposit(EMERALD, TREASURY);
            villages(helper).save(village);
            markets(helper).limitOrders(new OrderLimiter.Rate(1_000_000, 1));
            var villager = helper.spawn(EntityType.VILLAGER, CENTER.above().east(2));
            villager.setNoAi(true);
            var player = connectPlayer(helper);
            var at = helper.absolutePos(CENTER.above());
            player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            return new Fixture(helper, village, villager, player);
        }

        /** A survival player on a fake connection, like {@code makeMockServerPlayerInLevel} (deprecated) does. */
        private static ServerPlayer connectPlayer(GameTestHelper helper) {
            return GameTestSupport.connectPlayer(helper, "market-tester");
        }

        /** Use on the villager, as the client sends it, sneaking or not. */
        void use(boolean sneaking) {
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(villager, sneaking, InteractionHand.MAIN_HAND));
        }

        void openMarket() {
            use(true);
            if (offer().isEmpty()) {
                throw helper.assertionException(Component.literal("sneak-using a villager should open the market"));
            }
        }

        /**
         * Use on the stall block with an empty hand, sneaking or not, as both loaders forward it
         * (a fake player's use-on packet is dropped by vanilla before the loader event).
         */
        void useStall(boolean sneaking) {
            player.setShiftKeyDown(sneaking);
            var result = CityMustGrow.running().orElseThrow().onBlockUse(player, InteractionHand.MAIN_HAND,
                    helper.absolutePos(STALL));
            player.setShiftKeyDown(false);
            if (!sneaking && result != InteractionResult.PASS) {
                throw helper.assertionException(Component.literal("a plain use must leave the stall to vanilla"));
            }
        }

        /** An order as the client sends it (any content: a cheating client may send anything). */
        void order(String item, boolean selling, int stacks) {
            markets(helper).onOrder(player, new MarketOrder(item, selling, stacks));
        }

        Optional<MarketOffer> offer() {
            return markets(helper).showing(player);
        }

        static Markets markets(GameTestHelper helper) {
            return CityMustGrow.running().orElseThrow(() -> helper.assertionException(
                    Component.literal("the mod is not running"))).markets();
        }

        void give(Item item, int amount) {
            for (int left = amount; left > 0; left -= item.getDefaultMaxStackSize()) {
                player.getInventory().add(new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize())));
            }
        }

        long count(Item item) {
            return items().stream().filter(stack -> stack.is(item)).mapToLong(ItemStack::getCount).sum();
        }

        long stock(ResourceId item) {
            return village.stockpile().amount(item);
        }

        private List<ItemStack> items() {
            var inventory = player.getInventory();
            return IntStream.range(0, inventory.getContainerSize()).mapToObj(inventory::getItem).toList();
        }

        void close() {
            helper.getLevel().getServer().getPlayerList().remove(player);
            villager.discard();
            villages(helper).remove(village.id());
        }
    }
}
