package com.devscafe.citymustgrow.gametest;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.info.VillageBoardBlocks;
import com.devscafe.citymustgrow.common.config.ServerConfig;
import com.devscafe.citymustgrow.common.trade.LevelMerchants;
import com.devscafe.citymustgrow.common.trade.Markets;
import com.devscafe.citymustgrow.common.trade.TradingDeskBlocks;
import com.devscafe.citymustgrow.protocol.TradeMenu;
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
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * The village market, driven like a connected (fake) player would: the village board (or its
 * merchant) opens it, villagers do not trade on their own, orders sell and buy in bulk against the
 * village stock and treasury, and no order of any kind, however malformed, creates or loses goods.
 */
final class MarketGameTests {

    private static final BlockPos CENTER = new BlockPos(8, 1, 5);
    private static final BlockPos BOARD = new BlockPos(9, 1, 6);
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
        helper.setBlock(BOARD.west(2), Blocks.COMPOSTER);

        // Villagers do not trade on their own, nor do their job sites: a village trades at its board.
        fixture.farmer();
        fixture.use(false);
        fixture.use(true);
        var mod = CityMustGrow.running().orElseThrow();
        mod.onBlockUse(fixture.player, InteractionHand.MAIN_HAND, helper.absolutePos(BOARD.west(2)));
        helper.assertTrue(fixture.offer().isEmpty() && !(fixture.player.containerMenu instanceof MerchantMenu),
                "a use on a villager or its job site opens no trade, neither the market nor vanilla's");
        helper.assertTrue(mod.cards().showing(fixture.player).isPresent(), "a use on a villager opens its card");
        fixture.openMarket();
        var offer = fixture.offer().orElseThrow();
        helper.assertTrue(offer.stall().isEmpty(), "the board is the whole village's market, no one stall's, got " + offer.stall());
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

    /**
     * A use on one of the people opens their card, always (decision missoes §1); their trades open
     * from it, in the kit's trade screen ({@link TradeMenu}), only with the server's
     * {@code trading.vanilla} on. The switch is put back in the same tick.
     */
    static void villagersTradeFromTheirCardOnlyWithTheSwitchOn(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Antiga");
        fixture.farmer();
        var mod = CityMustGrow.running().orElseThrow();
        var file = mod.configFile();
        var kept = file.config();
        var ask = new com.devscafe.citymustgrow.protocol.VillagerAsk(fixture.villager.getId(),
                com.devscafe.citymustgrow.protocol.VillagerAsk.What.TRADE);

        fixture.player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(fixture.villager, false,
                InteractionHand.OFF_HAND));
        boolean offHand = fixture.player.containerMenu instanceof MerchantMenu;
        fixture.player.closeContainer();
        fixture.use(false);
        boolean cardOff = !(fixture.player.containerMenu instanceof MerchantMenu) && mod.cards().showing(fixture.player).isPresent();
        boolean offersOff = mod.cards().showing(fixture.player).map(com.devscafe.citymustgrow.protocol.VillagerCard::trades)
                .orElse(true);
        boolean tradedOff = mod.cards().onAsk(fixture.player, ask);
        boolean cardOn;
        boolean offersOn;
        boolean tradedOn;
        boolean kitMenu;
        try {
            file.use(new ServerConfig(kept.switches(), kept.detection(), kept.maxConcurrentWorks(), kept.lifecycle(),
                    kept.mergeWithinBlocks(), kept.colonization(), kept.cartographerRequired(), true));
            fixture.use(false);
            cardOn = !(fixture.player.containerMenu instanceof MerchantMenu) && mod.cards().showing(fixture.player).isPresent();
            offersOn = mod.cards().showing(fixture.player).map(com.devscafe.citymustgrow.protocol.VillagerCard::trades).orElse(false);
            tradedOn = mod.cards().onAsk(fixture.player, ask);
            kitMenu = fixture.player.containerMenu instanceof TradeMenu menu && !menu.getOffers().isEmpty()
                    && menu.getType() == TradeMenu.type();
        } finally {
            file.use(kept);
        }
        fixture.player.closeContainer();
        mod.cards().onClose(fixture.player);
        fixture.close();
        helper.assertTrue(!offHand, "a use with the off hand opens no trades (playtest 2026-12-19)");
        helper.assertTrue(cardOff && cardOn, "a plain use opens the card, with the switch off and on");
        helper.assertTrue(!offersOff && !tradedOff, "with the switch off the card offers no trades and none open");
        helper.assertTrue(offersOn && tradedOn, "with the switch on the card offers the trades and they open");
        helper.assertTrue(kitMenu, "the trades open in the kit's trade menu, with the farmer's offers");
        helper.succeed();
    }

    /**
     * The board opens the market of a village with no merchant, only for the player who used it and
     * while it stands; a village with a market trades at its desk, not at its board.
     */
    static void theBoardOpensTheMarketOfAVillageWithoutAMerchant(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira do Quadro");
        var mod = CityMustGrow.running().orElseThrow();

        boolean unasked = mod.onBoardMarket(fixture.player);
        boolean atBoard = fixture.useBoard();
        var stall = fixture.offer().map(MarketOffer::stall).orElse("closed");
        Fixture.markets(helper).onClose(fixture.player);
        helper.setBlock(BOARD, Blocks.AIR);
        boolean boardGone = mod.onBoardMarket(fixture.player);
        fixture.village.plan().add(new Lot(LevelMerchants.MARKET,
                SettlementScanner.position(helper.absolutePos(new BlockPos(1, 0, 1))), 3, 3));
        boolean withMerchant = fixture.useBoard();
        var afterMerchant = fixture.offer();

        fixture.close();
        helper.assertTrue(!unasked, "no market for a player who used no board");
        helper.assertTrue(atBoard && stall.isEmpty(), "the board opens the village's market, got " + stall);
        helper.assertTrue(!boardGone, "a board taken down opens nothing");
        helper.assertTrue(!withMerchant && afterMerchant.isEmpty(), "a village with a market trades at its merchant");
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
     * R4.10: a player carrying emeralds who takes goods from the village chest pays for them, as
     * over the counter: no theft, the emeralds go to the treasury.
     */
    static void takingFromTheWarehouseWithEmeraldsPaysForTheGoods(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Honesta");
        fixture.village.stockpile().deposit(ResourceId.parse("oak_log"), 5);
        fixture.village.stockpile().deposit(IRON, 8);
        fixture.player.getInventory().add(new net.minecraft.world.item.ItemStack(Items.EMERALD, 64));
        var trader = new TraderId(fixture.player.getUUID());
        var ledger = Markets.ledger(helper.getLevel());
        long[] treasury = new long[1];

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(fixture.village.storehouse().isPresent(), "the village should build its chest"))
                .thenExecute(() -> {
                    treasury[0] = fixture.stock(EMERALD);
                    var chest = GameTestSupport.openVillageChest(helper, fixture.player, fixture.village);
                    GameTestSupport.shiftClick(helper, chest, fixture.player, Items.IRON_INGOT, true);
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
            if (!helper.getBlockState(BOARD).is(VillageBoardBlocks.block())) {
                helper.setBlock(BOARD, VillageBoardBlocks.block());
            }
            CityMustGrow.running().orElseThrow().onBoardUse(player, helper.absolutePos(BOARD));
            CityMustGrow.running().orElseThrow().onBoardMarket(player);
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
     * Taking goods from the village chest without the emeralds to pay is theft: the village writes it down
     * against the player, who then cannot sell those goods back to it.
     */
    static void takingFromTheWarehouseIsTheft(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Roubada");
        fixture.village.stockpile().deposit(ResourceId.parse("oak_log"), 5);
        fixture.village.stockpile().deposit(IRON, 64);
        var trader = new TraderId(fixture.player.getUUID());
        var ledger = Markets.ledger(helper.getLevel());

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(fixture.village.storehouse().isPresent(), "the village should build its chest"))
                .thenExecute(() -> {
                    var chest = GameTestSupport.openVillageChest(helper, fixture.player, fixture.village);
                    GameTestSupport.shiftClick(helper, chest, fixture.player, Items.IRON_INGOT, true);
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

    /**
     * A built market lot gets a trading desk, which is the merchant's job site; using the desk, or a
     * villager working at it, opens the village's market.
     */
    static void aMarketHasATradingDeskAndItsMerchantOpensTheMarket(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Posto");
        var stall = new BlockPos(12, 1, 2);
        fixture.village.plan().add(new Lot(LevelMerchants.MARKET,
                SettlementScanner.position(helper.absolutePos(new BlockPos(11, 0, 1))), 3, 3));
        villages(helper).save(fixture.village);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertBlockPresent(TradingDeskBlocks.block(), stall))
                .thenExecute(() -> {
                    var poi = helper.getLevel().getPoiManager().getType(helper.absolutePos(stall));
                    helper.assertTrue(poi.map(type -> type.is(TradingDeskBlocks.POI_KEY)).orElse(false),
                            "the desk should be a job site, got " + poi);
                    helper.assertTrue(poi.map(type -> type.is(net.minecraft.tags.PoiTypeTags.ACQUIRABLE_JOB_SITE)).orElse(false),
                            "a jobless villager should look for desks too");
                    var merchants = Fixture.markets(helper);
                    helper.useBlock(stall, fixture.player);
                    helper.assertTrue(fixture.offer().map(offer -> offer.stall().equals("citymustgrow:merchant")).orElse(false),
                            "a use on the desk should open the market");
                    merchants.onClose(fixture.player);

                    var villager = fixture.villager;
                    villager.setVillagerData(villager.getVillagerData()
                            .withProfession(helper.getLevel().registryAccess(), TradingDeskBlocks.PROFESSION_KEY));
                    helper.assertTrue(Markets.isMerchant(villager), "a villager at the desk is a merchant");
                    fixture.player.connection.handleInteract(
                            ServerboundInteractPacket.createInteractionPacket(villager, false, InteractionHand.MAIN_HAND));
                    helper.assertTrue(fixture.offer().map(offer -> offer.stall().equals("citymustgrow:merchant")).orElse(false),
                            "a plain use on the merchant should open the market");
                    fixture.close();
                })
                .thenSucceed();
    }

    /**
     * The book at the board asks for the village's census: everyone living, the villager near as it
     * is now and one whose body is away as the census knows them; nothing once the board is gone.
     */
    static void theBookAtTheBoardGivesTheVillagesCensus(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira do Censo");
        var mod = CityMustGrow.running().orElseThrow();
        var census = fixture.village.census();
        var here = census.arrive(fixture.village.day());
        census.bind(here.id(), fixture.villager.getUUID());
        var away = census.arrive(fixture.village.day());
        villages(helper).save(fixture.village);

        var unasked = mod.onCensusRequest(fixture.player);
        fixture.useBoard();
        Fixture.markets(helper).onClose(fixture.player);
        var panel = mod.onCensusRequest(fixture.player);
        helper.setBlock(BOARD, Blocks.AIR);
        var boardGone = mod.onCensusRequest(fixture.player);

        fixture.close();
        helper.assertTrue(unasked.isEmpty(), "no census for a player who used no board");
        helper.assertTrue(panel.isPresent() && panel.get().village().equals("Feira do Censo") && panel.get().people().size() == 2,
                "the board gives the village's census: " + panel);
        var people = panel.orElseThrow().people();
        helper.assertTrue(people.stream().anyMatch(person -> person.name().equals(here.fullName())
                        && person.entity() == fixture.villager.getId() && person.job().isEmpty() && person.health() == 100),
                "the villager near is shown as it is: " + people);
        helper.assertTrue(people.stream().anyMatch(person -> person.name().equals(away.fullName()) && !person.loaded()),
                "one whose body is away is shown as the census knows them: " + people);
        helper.assertTrue(boardGone.isEmpty(), "a board taken down gives nothing");
        helper.succeed();
    }

    /** A village with a treasury, a villager of it and a connected player standing next to them. */
    private record Fixture(GameTestHelper helper, Village village, Actor villager, ServerPlayer player) {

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
            var villager = GameTestSupport.townsfolk(helper, CENTER.above().east(2));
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

        /** A farmer of the first level, with its vanilla trades. */
        void farmer() {
            var farmer = helper.getLevel().registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION)
                    .getOrThrow(VillagerProfession.FARMER);
            villager.setVillagerData(villager.getVillagerData().withProfession(farmer).withLevel(1));
            if (villager.getOffers().isEmpty()) {
                throw helper.assertionException(Component.literal("a farmer should have vanilla trades"));
            }
        }

        /** Uses the village board (set by the player if it is not there), then asks for its market from the book. */
        boolean useBoard() {
            if (!helper.getBlockState(BOARD).is(VillageBoardBlocks.block())) {
                helper.setBlock(BOARD, VillageBoardBlocks.block());
            }
            var mod = CityMustGrow.running().orElseThrow();
            mod.onBoardUse(player, helper.absolutePos(BOARD));
            return mod.onBoardMarket(player);
        }

        void openMarket() {
            if (!useBoard() || offer().isEmpty()) {
                throw helper.assertionException(Component.literal("the village board should open the market"));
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
