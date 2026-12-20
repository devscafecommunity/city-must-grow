package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.commerce.HorseDealers;
import com.devscafe.citymustgrow.common.commerce.HorseDeedItem;
import com.devscafe.citymustgrow.common.commerce.HorseDeeds;
import com.devscafe.citymustgrow.common.commerce.LuxuryItems;
import com.devscafe.citymustgrow.common.commerce.WaresStall;
import com.devscafe.citymustgrow.common.info.VillageBoardBlocks;
import com.devscafe.citymustgrow.common.profession.OwnProfession;
import com.devscafe.citymustgrow.common.profession.OwnTrades;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.commerce.HorseDealing;
import com.devscafe.citymustgrow.core.commerce.HorseGrade;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.trade.OrderLimiter;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.MarketOrder;
import com.devscafe.citymustgrow.protocol.TradeMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.gametest.framework.GameTestHelper;

/**
 * The trades beyond the market (decision comercios) as the game plays them: the horse dealer's
 * stall, deeds that bring horses and take them in, the smiths' stalls, the goods each landscape
 * makes and the Trade a sale far from home teaches.
 */
final class CommerceGameTests {

    private static final BlockPos CENTER = new BlockPos(8, 1, 5);
    private static final BlockPos BOARD = new BlockPos(9, 1, 6);
    private static final ResourceId SILK = ResourceId.parse("citymustgrow:silk");
    private static final ResourceId EMERALD = ResourceId.parse("emerald");

    private CommerceGameTests() {
    }

    /** A survival player standing at the test's center. */
    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = GameTestSupport.connectPlayer(helper, name);
        var at = helper.absolutePos(CENTER.above());
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }

    /** One of the people of {@code profession} at {@code level}, standing still two blocks from the center. */
    private static Actor seller(GameTestHelper helper, net.minecraft.resources.ResourceKey<VillagerProfession> profession, int level) {
        var seller = GameTestSupport.townsfolk(helper, CENTER.above().east(2));
        seller.setNoAi(true);
        GameTestSupport.trade(seller, profession, level);
        return seller;
    }

    private static void use(ServerPlayer player, Actor target, boolean sneaking) {
        player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(target, sneaking, InteractionHand.MAIN_HAND));
    }

    private static List<MerchantOffer> horses(List<MerchantOffer> offers) {
        return offers.stream().filter(offer -> HorseDeeds.read(offer.getResult()).isPresent()).toList();
    }

    private static void done(GameTestHelper helper, ServerPlayer player, Actor... people) {
        helper.getLevel().getServer().getPlayerList().remove(player);
        for (var person : people) {
            person.discard();
        }
    }

    /**
     * A plain use on a horse dealer opens their stall: today's horses as deeds with their numbers to
     * read, the same for everyone all day, a blank deed for paper and the gear of their file; sneaking,
     * their card instead. A rider is shown more horses.
     */
    static void aHorseDealerSellsTodaysHorsesWithTheirNumbersOnTheirDeeds(GameTestHelper helper) {
        var dealer = seller(helper, OwnProfession.HORSE_DEALER.professionKey(), 1);
        var player = player(helper, "horse-buyer");

        use(player, dealer, true);
        boolean cardWhenSneaking = !(player.containerMenu instanceof TradeMenu);
        use(player, dealer, false);
        var menu = player.containerMenu instanceof TradeMenu trade ? Optional.of(trade) : Optional.<TradeMenu>empty();
        var offers = menu.map(trade -> List.copyOf(trade.getOffers())).orElse(List.of());
        player.closeContainer();
        var deeds = horses(offers).stream().map(offer -> HorseDeeds.read(offer.getResult()).orElseThrow()).toList();
        var again = horses(HorseDealers.stall(dealer, player).offers()).stream()
                .map(offer -> HorseDeeds.read(offer.getResult()).orElseThrow()).toList();
        var lore = horses(offers).stream().map(offer -> offer.getResult().getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().size())
                .toList();
        boolean blank = offers.stream().anyMatch(offer -> offer.getResult().is(HorseDeedItem.get())
                && HorseDeeds.read(offer.getResult()).isEmpty() && offer.getCostA().is(Items.PAPER));
        boolean saddle = offers.stream().anyMatch(offer -> offer.getResult().is(Items.SADDLE));
        // A rider of ten levels: five horses (decision comercios §2).
        Sheets.data(helper.getLevel()).put(player.getUUID(), new Sheet(Map.of(Skill.RIDING, 650_000L), List.of(), Map.of()));
        int riderSees = horses(HorseDealers.stall(dealer, player).offers()).size();

        done(helper, player, dealer);
        helper.assertTrue(cardWhenSneaking, "sneaking leaves the dealer to their card");
        helper.assertTrue(menu.isPresent(), "a plain use opens the dealer's stall");
        helper.assertTrue(deeds.size() == HorseDealing.lots(0) && deeds.stream().allMatch(deed ->
                        deed.grade() == HorseGrade.NAG || deed.grade() == HorseGrade.HACKNEY),
                "a novice is shown three common horses: " + deeds);
        helper.assertTrue(deeds.equals(again), "the same horses all day: " + deeds + " then " + again);
        helper.assertTrue(lore.stream().allMatch(lines -> lines == 4), "each deed shows coat, speed, jump, health: " + lore);
        helper.assertTrue(blank && saddle, "a blank deed for paper and a saddle among the gear: " + offers.stream()
                .map(offer -> offer.getResult().toString()).toList());
        helper.assertTrue(riderSees == HorseDealing.lots(10), "a rider of ten is shown " + HorseDealing.lots(10) + ": " + riderSees);
        helper.succeed();
    }

    /** A deed bought is a horse once a day; read, it brings the horse: tamed, saddled, the reader's, with the deed's numbers. */
    static void aDeedBoughtBringsItsHorseTamedSaddledAndTheBuyers(GameTestHelper helper) {
        var dealer = seller(helper, OwnProfession.HORSE_DEALER.professionKey(), 1);
        var player = player(helper, "horse-rider");
        var stall = HorseDealers.stall(dealer, player);
        var first = horses(stall.offers()).getFirst();
        var deed = HorseDeeds.read(first.getResult()).orElseThrow();
        stall.notifyTrade(first);
        int left = horses(HorseDealers.stall(dealer, player).offers()).size();

        player.setItemInHand(InteractionHand.MAIN_HAND, first.getResult().copy());
        var used = HorseDeeds.release(player, InteractionHand.MAIN_HAND);
        var horses = helper.getLevel().getEntitiesOfClass(Horse.class, player.getBoundingBox().inflate(4));
        var horse = horses.isEmpty() ? null : horses.getFirst();
        boolean deedSpent = player.getMainHandItem().isEmpty();
        var problems = new ArrayList<String>();
        if (horse == null) {
            problems.add("no horse came");
        } else {
            if (!horse.isTamed() || !player.equals(horse.getOwner())) {
                problems.add("not tamed by the reader");
            }
            if (!horse.getItemBySlot(EquipmentSlot.SADDLE).is(Items.SADDLE)) {
                problems.add("not saddled");
            }
            if (Math.abs(horse.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) - deed.stats().speed()) > 1e-9
                    || Math.abs(horse.getAttributeBaseValue(Attributes.JUMP_STRENGTH) - deed.stats().jump()) > 1e-9
                    || horse.getMaxHealth() != (float) deed.stats().health()) {
                problems.add("numbers " + horse.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) + "/" + horse.getMaxHealth() + " for " + deed);
            }
            horse.discard();
        }
        done(helper, player, dealer);
        helper.assertTrue(left == HorseDealing.lots(0) - 1, "a horse bought is gone from the stall for the day: " + left);
        helper.assertTrue(used.consumesAction() && deedSpent, "the deed is read and spent: " + used);
        helper.assertTrue(problems.isEmpty(), "the deed's horse: " + problems);
        helper.succeed();
    }

    /**
     * A blank deed on one's own horse signs it over only before a horse dealer: away from one it is
     * refused; by one the horse goes on paper, its saddle back to its owner, and the dealer offers to
     * buy that deed at half its worth.
     */
    static void aBlankDeedSignsOnesOwnHorseOverBeforeADealerWhoBuysItBack(GameTestHelper helper) {
        var player = player(helper, "horse-seller");
        var horse = EntityType.HORSE.create(helper.getLevel(), EntitySpawnReason.MOB_SUMMONED);
        var at = helper.absoluteVec(net.minecraft.world.phys.Vec3.atBottomCenterOf(CENTER.above().west(2)));
        horse.snapTo(at.x, at.y, at.z, 0, 0);
        horse.setTamed(true);
        horse.setOwner(player);
        horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        horse.setNoAi(true);
        helper.getLevel().addFreshEntity(horse);
        player.setItemInHand(InteractionHand.MAIN_HAND, HorseDeeds.blank());

        var alone = HorseDeeds.onEntityUse(player, InteractionHand.MAIN_HAND, horse);
        boolean stayed = horse.isAlive();
        var dealer = seller(helper, OwnProfession.HORSE_DEALER.professionKey(), 1);
        var before = HorseDeeds.of(horse);
        var signed = HorseDeeds.onEntityUse(player, InteractionHand.MAIN_HAND, horse);
        var inventory = player.getInventory();
        var written = java.util.stream.IntStream.range(0, inventory.getContainerSize()).mapToObj(inventory::getItem)
                .filter(stack -> HorseDeeds.read(stack).isPresent()).findFirst();
        boolean saddleBack = inventory.contains(new ItemStack(Items.SADDLE));
        var back = written.flatMap(deed -> HorseDealers.stall(dealer, player).offers().stream()
                .filter(offer -> offer.satisfiedBy(deed, ItemStack.EMPTY) && offer.getResult().is(Items.EMERALD)).findFirst());

        done(helper, player, dealer);
        helper.assertTrue(alone == InteractionResult.FAIL && stayed, "away from a dealer the horse stays a horse: " + alone);
        helper.assertTrue(signed.consumesAction() && !horse.isAlive(), "before a dealer the horse goes on paper: " + signed);
        helper.assertTrue(written.flatMap(HorseDeeds::read).filter(before::equals).isPresent(),
                "the deed holds that very horse: " + written.flatMap(HorseDeeds::read) + " for " + before);
        helper.assertTrue(saddleBack, "its saddle goes back to its owner");
        long worth = HorseDealing.buyBack(before.grade(), before.stats(), 0);
        helper.assertTrue(back.filter(offer -> offer.getResult().getCount() == worth).isPresent(),
                "the dealer buys that deed back for " + worth + ": " + back.map(offer -> offer.getResult().toString()));
        helper.succeed();
    }

    /** The forge's smiths sell from their stalls: the weaponsmith the mod's weapons, more of them at a higher level; the armourer the shields. */
    static void theForgesSmithsSellTheModsWeaponsAndShieldsByTheirLevel(GameTestHelper helper) {
        var player = player(helper, "arms-buyer");
        var novice = seller(helper, VillagerProfession.WEAPONSMITH, 1);
        use(player, novice, false);
        var noviceSells = player.containerMenu instanceof TradeMenu trade ? results(trade.getOffers()) : List.<String>of();
        player.closeContainer();
        novice.discard();
        var master = seller(helper, VillagerProfession.WEAPONSMITH, 5);
        use(player, master, false);
        var masterSells = player.containerMenu instanceof TradeMenu trade ? results(trade.getOffers()) : List.<String>of();
        player.closeContainer();
        master.discard();
        var armourer = seller(helper, VillagerProfession.ARMORER, 2);
        use(player, armourer, false);
        var armourerSells = player.containerMenu instanceof TradeMenu trade ? results(trade.getOffers()) : List.<String>of();
        player.closeContainer();
        // Every offer of every stall file names items the game knows (the unit tests cannot see the mod's).
        var unknown = new ArrayList<String>();
        for (var trade : List.of("weaponsmith", "armorer")) {
            var wares = WaresStall.wares(ResourceId.parse("minecraft:" + trade));
            for (int level = OwnTrades.FIRST_LEVEL; level <= OwnTrades.LAST_LEVEL; level++) {
                int at = level;
                OwnTrades.of(wares, level).orElse(List.of()).stream().filter(offer -> offer.make().isEmpty())
                        .forEach(offer -> unknown.add(trade + " " + at + ": " + offer));
            }
        }

        done(helper, player, armourer);
        helper.assertTrue(noviceSells.containsAll(List.of("citymustgrow:dagger", "citymustgrow:short_sword", "citymustgrow:javelin"))
                && !noviceSells.contains("citymustgrow:war_hammer"), "a novice weaponsmith sells the light weapons: " + noviceSells);
        helper.assertTrue(masterSells.contains("citymustgrow:war_hammer") && masterSells.containsAll(noviceSells),
                "a master all of them: " + masterSells);
        helper.assertTrue(armourerSells.containsAll(List.of("citymustgrow:round_shield", "citymustgrow:heater_shield"))
                && !armourerSells.contains("citymustgrow:tower_shield"), "an armourer of the second level its shields: " + armourerSells);
        helper.assertTrue(unknown.isEmpty(), "every stall offer is of a known item: " + unknown);
        helper.succeed();
    }

    private static List<String> results(List<MerchantOffer> offers) {
        return offers.stream().map(offer -> BuiltInRegistries.ITEM.getKey(offer.getResult().getItem()).toString()).toList();
    }

    /**
     * Through the mod's own simulator, a jungle village makes silk and indigo and no spices; its
     * market sells silk cheaper than one of the plains that makes none; the silk says where it is
     * made.
     */
    static void aVillageMakesTheGoodsOfItsLandscapeAndSellsThemCheap(GameTestHelper helper) {
        var level = helper.getLevel();
        var mod = CityMustGrow.running().orElseThrow();
        var jungle = village(helper, "Seda", Landscape.JUNGLE, 20);
        var plains = village(helper, "Trigal", Landscape.PLAINS, 20);
        mod.simulator().advanceTo(jungle, level.getGameTime() + 10 * GameTime.TICKS_PER_DAY);
        mod.simulator().advanceTo(plains, level.getGameTime() + 10 * GameTime.TICKS_PER_DAY);
        long silk = jungle.stockpile().amount(SILK);
        long indigo = jungle.stockpile().amount(ResourceId.parse("citymustgrow:indigo"));
        long spices = jungle.stockpile().amount(ResourceId.parse("citymustgrow:spices"));
        long plainsSilk = plains.stockpile().amount(SILK);
        var service = mod.markets().service(level);
        var trader = new TraderId(UUID.nameUUIDFromBytes("goods-trader".getBytes()));
        var cheap = service.quote(jungle, trader, SILK, 1);
        var dear = service.quote(plains, trader, SILK, 1);
        var lore = new ItemStack(LuxuryItems.get("silk")).getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
        boolean origin = !lore.isEmpty() && lore.getFirst().getContents() instanceof TranslatableContents from
                && from.getKey().equals("citymustgrow.goods.from");

        GameTestSupport.villages(helper).remove(jungle.id());
        GameTestSupport.villages(helper).remove(plains.id());
        helper.assertTrue(silk >= 10 && indigo >= 10 && spices == 0, "the jungle makes its goods: silk " + silk + ", indigo "
                + indigo + ", spices " + spices);
        helper.assertTrue(plainsSilk == 0, "the plains make no silk: " + plainsSilk);
        helper.assertTrue(cheap.isPresent() && dear.isPresent() && cheap.get().unitPrice() * 1.5 < dear.get().unitPrice(),
                "silk is cheap where it is made and dear where it is not: " + cheap.map(q -> q.unitPrice()) + " vs "
                        + dear.map(q -> q.unitPrice()));
        helper.assertTrue(origin, "the silk says where it is made: " + lore);
        helper.succeed();
    }

    private static Village village(GameTestHelper helper, String name, Landscape landscape, int people) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), landscape), name, level.getSeed(), level.getGameTime());
        village.growPopulation(people);
        village.updateHomes(people);
        village.stockpile().deposit(ResourceId.parse("bread"), 10_000);
        village.stockpile().deposit(EMERALD, 500);
        return village;
    }

    /** Silk sold at a village of the plains is a trade run and teaches Trade once more; sold where it is made, it does not. */
    static void sellingGoodsFarFromWhereTheyAreMadeTeachesTradeOnceMore(GameTestHelper helper) {
        var level = helper.getLevel();
        var mod = CityMustGrow.running().orElseThrow();
        mod.markets().limitOrders(new OrderLimiter.Rate(1_000_000, 1));
        var player = player(helper, "goods-runner");
        long atHome = sellSilkAt(helper, mod, player, Landscape.JUNGLE);
        long afar = sellSilkAt(helper, mod, player, Landscape.PLAINS);
        mod.markets().limitOrders(OrderLimiter.DEFAULT);
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.setBlock(BOARD, Blocks.AIR);

        helper.assertTrue(atHome == 0, "silk sold where it is made is no trade run: " + atHome);
        helper.assertTrue(afar > 0, "silk sold on the plains is: " + afar + " emeralds of a trade run");
        helper.succeed();
    }

    /** Sells eight silk at the board's market of a new village of {@code landscape}; the emeralds of trade runs it taught. */
    private static long sellSilkAt(GameTestHelper helper, CityMustGrow mod, ServerPlayer player, Landscape landscape) {
        var village = village(helper, "Feira de " + landscape, landscape, 12);
        GameTestSupport.villages(helper).save(village);
        helper.setBlock(BOARD, VillageBoardBlocks.block());
        long before = Sheets.of(helper.getLevel(), player.getUUID()).tally(Practice.TRADE_RUN_EMERALD);
        player.getInventory().add(new ItemStack(LuxuryItems.get("silk"), 8));
        mod.onBoardUse(player, helper.absolutePos(BOARD));
        if (!mod.onBoardMarket(player)) {
            throw helper.assertionException(Component.literal("the board should open the market of " + village.name()));
        }
        mod.markets().onOrder(player, new MarketOrder(SILK.toString(), true, 0));
        mod.markets().onClose(player);
        GameTestSupport.villages(helper).remove(village.id());
        return Sheets.of(helper.getLevel(), player.getUUID()).tally(Practice.TRADE_RUN_EMERALD) - before;
    }
}
