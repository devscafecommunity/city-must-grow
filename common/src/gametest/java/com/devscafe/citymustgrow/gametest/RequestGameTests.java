package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.request.Requests;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.request.Quality;
import com.devscafe.citymustgrow.core.request.Request;
import com.devscafe.citymustgrow.core.request.RequestBook;
import com.devscafe.citymustgrow.core.trade.OrderLimiter;
import com.devscafe.citymustgrow.protocol.VillagerAsk;
import com.devscafe.citymustgrow.protocol.VillagerCard;
import com.devscafe.citymustgrow.protocol.RequestAction;
import com.devscafe.citymustgrow.protocol.RequestState;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * The villagers' requests, driven like a connected (fake) player would: the gesture opens the
 * screen, actions are the payloads the client would send, and the server owes the player exactly
 * what the rules allow however the payload is forged.
 */
final class RequestGameTests {

    private static final BlockPos AT = new BlockPos(8, 1, 5);
    private static final ResourceId IRON_PICKAXE = ResourceId.parse("iron_pickaxe");

    private RequestGameTests() {
    }

    /** Materials and fee are consumed when the order is placed, the item arrives after the work and is a valid enchanted one. */
    static void aRequestConsumesMaterialsAndFeeAndDeliversAnEnchantedItem(GameTestHelper helper) {
        var fixture = Fixture.create(helper, 5);
        fixture.give(Items.IRON_INGOT, 4);
        fixture.give(Items.STICK, 2);
        fixture.give(Items.EMERALD, 40);

        helper.assertTrue(fixture.use(false, true) == InteractionResult.PASS && fixture.state().isEmpty(),
                "a plain use of a villager stays vanilla: no requests screen");
        helper.assertTrue(fixture.use(true, false) == InteractionResult.PASS && fixture.state().isEmpty(),
                "sneak + use without a book is the market's gesture, not the requests'");
        helper.assertTrue(fixture.use(true, true) == InteractionResult.SUCCESS, "sneak + use with a book opens the requests");
        var state = fixture.state().orElseThrow(() -> helper.assertionException(Component.literal("the screen should be open")));
        var option = state.options().stream().filter(o -> o.item().equals("minecraft:iron_pickaxe")).findFirst()
                .orElseThrow(() -> helper.assertionException(Component.literal("a toolsmith makes iron pickaxes")));
        helper.assertTrue(!option.locked() && state.level() == 5 && state.profession().equals("minecraft:toolsmith"),
                "a master toolsmith has it unlocked: " + state);
        var grade = option.grades().get(3);
        helper.assertTrue(grade.maxLevels() <= Quality.VANILLA_MAX && grade.minLevels() >= Quality.VANILLA_MIN,
                "the grade rolls inside vanilla's 5..19: " + grade);
        helper.assertTrue(state.rare().stream().anyMatch(rare -> rare.enchantment().equals("minecraft:mending") && !rare.locked()),
                "mending is on offer to the last villager level: " + state.rare());

        var placed = fixture.act(RequestAction.place("minecraft:iron_pickaxe", 3, ""));
        helper.assertTrue(placed.notice().key().equals("citymustgrow.requests.placed"), "the order should be placed: " + placed.notice());
        helper.assertTrue(fixture.count(Items.IRON_INGOT) == 1 && fixture.count(Items.STICK) == 0,
                "the materials are consumed: iron " + fixture.count(Items.IRON_INGOT) + ", sticks " + fixture.count(Items.STICK));
        helper.assertTrue(fixture.count(Items.EMERALD) == 40 - grade.fee(), "the fee is consumed (a sink): emeralds "
                + fixture.count(Items.EMERALD) + ", fee " + grade.fee());
        helper.assertTrue(placed.deliveries().size() == 1 && !placed.deliveries().getFirst().ready()
                && placed.deliveries().getFirst().levels() >= grade.minLevels()
                && placed.deliveries().getFirst().levels() <= grade.maxLevels(),
                "one delivery on its way, levels within the promised grade: " + placed.deliveries());
        long id = placed.deliveries().getFirst().id();

        var early = fixture.act(RequestAction.collect(id));
        helper.assertTrue(early.notice().key().endsWith("refused.not_ready") && fixture.count(Items.IRON_PICKAXE) == 0,
                "nothing is handed over before the work is done: " + early.notice());

        helper.startSequence()
                .thenIdle(310)
                .thenExecute(() -> {
                    var answer = fixture.act(RequestAction.collect(id));
                    helper.assertTrue(answer.notice().key().equals("citymustgrow.requests.collected"),
                            "the finished item should be collected: " + answer.notice());
                    var stack = fixture.find(Items.IRON_PICKAXE);
                    helper.assertTrue(!stack.isEmpty() && stack.isEnchanted(), "a valid enchanted pickaxe, got " + stack);
                    enchantments(stack).entrySet().forEach(entry -> helper.assertTrue(
                            entry.getIntValue() >= 1 && entry.getIntValue() <= entry.getKey().value().getMaxLevel(),
                            "no enchantment above its vanilla maximum: " + entry.getKey().getRegisteredName() + " " + entry.getIntValue()));
                    helper.assertTrue(answer.deliveries().isEmpty(), "the delivery leaves the queue once collected");
                    helper.assertTrue(fixture.act(RequestAction.collect(id)).notice().key().endsWith("refused.not_yours"),
                            "a delivery cannot be collected twice");
                    helper.assertTrue(fixture.count(Items.IRON_PICKAXE) == 1, "and only one pickaxe came out");
                    fixture.close();
                })
                .thenSucceed();
    }

    /** However a villager's level or the grade, the levels stay inside the vanilla range and the window of the level. */
    static void requestQualityNeverExceedsTheVanillaMaxForTheLevel(GameTestHelper helper) {
        var level = helper.getLevel();
        var rules = CityMustGrow.running().orElseThrow().requests().rules();
        var player = UUID.randomUUID();
        var villager = UUID.randomUUID();
        for (int villagerLevel = 1; villagerLevel <= 5; villagerLevel++) {
            var window = rules.window(villagerLevel);
            helper.assertTrue(window.min() == Quality.VANILLA_MIN && window.max() <= Quality.VANILLA_MAX,
                    "the window of level " + villagerLevel + " is inside vanilla's 5..19: " + window);
            for (int grade = 0; grade < Quality.GRADES; grade++) {
                var slice = Quality.slice(window, grade);
                for (int seed = 0; seed < 40; seed++) {
                    int levels = Quality.roll(SimRandom.seeded(seed * 31L + grade).fork(villagerLevel), window, grade);
                    helper.assertTrue(slice.contains(levels) && levels <= window.max() && levels <= Quality.VANILLA_MAX,
                            "levels " + levels + " outside " + slice + " (window " + window + ")");
                    var request = new Request(seed, villager, player, IRON_PICKAXE, grade, levels, seed * 7919L,
                            Optional.empty(), 0, 0, 0);
                    var stack = Requests.deliver(level, request);
                    helper.assertTrue(stack.is(Items.IRON_PICKAXE) && stack.isEnchanted(),
                            "every request delivers an enchanted pickaxe, got " + stack + " for " + levels + " levels");
                    enchantments(stack).entrySet().forEach(entry -> helper.assertTrue(
                            entry.getIntValue() >= 1 && entry.getIntValue() <= entry.getKey().value().getMaxLevel(),
                            "an enchantment above its vanilla maximum: " + entry.getKey().getRegisteredName() + " " + entry.getIntValue()));
                }
            }
        }
        // And through the real order flow: a young villager's best grade stays in its own small window.
        var fixture = Fixture.create(helper, 3);
        fixture.give(Items.IRON_INGOT, 3);
        fixture.give(Items.STICK, 2);
        fixture.give(Items.EMERALD, 64);
        fixture.open();
        var placed = fixture.act(RequestAction.place("minecraft:iron_pickaxe", Quality.GRADES - 1, ""));
        helper.assertTrue(placed.deliveries().size() == 1 && placed.deliveries().getFirst().levels() <= rules.window(3).max(),
                "levels within the window of a level 3 villager: " + placed.deliveries() + " " + placed.notice());
        fixture.close();
        helper.succeed();
    }

    /** Mending is the last level's expensive option, guaranteed when asked for. */
    static void mendingIsGuaranteedOnTheLastLevelOnly(GameTestHelper helper) {
        var master = Fixture.create(helper, 5);
        var apprentice = Fixture.create(helper, 4);
        for (var fixture : new Fixture[] {master, apprentice}) {
            fixture.give(Items.IRON_INGOT, 3);
            fixture.give(Items.STICK, 2);
            fixture.give(Items.EMERALD, 64);
            fixture.open();
        }

        var refused = apprentice.act(RequestAction.place("minecraft:iron_pickaxe", 0, "minecraft:mending"));
        helper.assertTrue(refused.notice().key().endsWith("refused.rare_level_too_low") && apprentice.count(Items.IRON_INGOT) == 3
                && apprentice.count(Items.EMERALD) == 64 && apprentice.state().orElseThrow().deliveries().isEmpty(),
                "a level 4 villager does not give mending, and nothing is taken: " + refused.notice());

        var plainFee = master.state().orElseThrow().options().stream().filter(o -> o.item().equals("minecraft:iron_pickaxe"))
                .findFirst().orElseThrow().grades().getFirst().fee();
        var placed = master.act(RequestAction.place("minecraft:iron_pickaxe", 0, "minecraft:mending"));
        var mendingSurcharge = placed.rare().stream().filter(rare -> rare.enchantment().equals("minecraft:mending"))
                .findFirst().orElseThrow().surcharge();
        helper.assertTrue(placed.notice().number() == plainFee + mendingSurcharge && mendingSurcharge > 0,
                "mending costs extra on top of the plain fee: " + placed.notice() + " vs " + plainFee);
        helper.assertTrue(placed.deliveries().getFirst().rare().equals("minecraft:mending"), "the delivery records it");

        var waiting = Requests.waiting(helper.getLevel(), master.villager.getUUID(), master.player.getUUID()).getFirst();
        var stack = Requests.deliver(helper.getLevel(), waiting);
        helper.assertTrue(stack.isEnchanted(), "enchanted");
        helper.assertTrue(enchantments(stack).keySet().stream()
                        .anyMatch(holder -> holder.is(net.minecraft.world.item.enchantment.Enchantments.MENDING)),
                "the item is guaranteed to carry mending: " + enchantments(stack));
        master.close();
        apprentice.close();
        helper.succeed();
    }

    /** The queue of a villager and the weekly caps per villager and per player refuse, taking nothing. */
    static void queueAndWeeklyCapsRefuse(GameTestHelper helper) {
        var level = helper.getLevel();
        var limits = CityMustGrow.running().orElseThrow().requests().rules().limits();

        // Per-player share of one villager's queue.
        var one = Fixture.create(helper, 5);
        one.give(Items.IRON_INGOT, 3 * (limits.queuePerPlayer() + 1));
        one.give(Items.STICK, 2 * (limits.queuePerPlayer() + 1));
        one.give(Items.EMERALD, 64);
        one.open();
        for (int i = 0; i < limits.queuePerPlayer(); i++) {
            helper.assertTrue(one.act(RequestAction.place("minecraft:iron_pickaxe", 0, "")).notice().done(), "order " + i + " is placed");
        }
        long iron = one.count(Items.IRON_INGOT);
        long emeralds = one.count(Items.EMERALD);
        var third = one.act(RequestAction.place("minecraft:iron_pickaxe", 0, ""));
        helper.assertTrue(third.notice().key().endsWith("refused.player_queue_full") && one.count(Items.IRON_INGOT) == iron
                && one.count(Items.EMERALD) == emeralds, "past the per-player share of the queue: " + third.notice());

        // The villager's whole queue, filled by others.
        var busy = Fixture.create(helper, 5);
        busy.give(Items.IRON_INGOT, 3);
        busy.give(Items.STICK, 2);
        busy.give(Items.EMERALD, 64);
        busy.open();
        var book = Requests.data(level).book();
        for (int i = 0; i < limits.queuePerVillager(); i++) {
            book.place(busy.villager.getUUID(), UUID.randomUUID(), IRON_PICKAXE, 0, 5, i, Optional.empty(), 0, level.getGameTime(), 100_000,
                    limits);
        }
        var full = busy.act(RequestAction.place("minecraft:iron_pickaxe", 0, ""));
        helper.assertTrue(full.notice().key().endsWith("refused.queue_full") && busy.count(Items.IRON_INGOT) == 3
                && busy.count(Items.EMERALD) == 64 && full.limits().queueUsed() == limits.queuePerVillager(),
                "the villager's queue is full: " + full.notice());

        // The villager's weekly cap: it already made all it will this week.
        var tired = Fixture.create(helper, 5);
        tired.give(Items.IRON_INGOT, 3);
        tired.give(Items.STICK, 2);
        tired.give(Items.EMERALD, 64);
        tired.open();
        exhaust(level, book, tired.villager.getUUID(), null, limits.weeklyPerVillager());
        var capped = tired.act(RequestAction.place("minecraft:iron_pickaxe", 0, ""));
        helper.assertTrue(capped.notice().key().endsWith("refused.villager_week") && tired.count(Items.EMERALD) == 64,
                "the villager's weekly cap: " + capped.notice());

        // The player's weekly cap, across villagers.
        var eager = Fixture.create(helper, 5);
        eager.give(Items.IRON_INGOT, 3);
        eager.give(Items.STICK, 2);
        eager.give(Items.EMERALD, 64);
        eager.open();
        exhaust(level, book, null, eager.player.getUUID(), limits.weeklyPerPlayer());
        var spent = eager.act(RequestAction.place("minecraft:iron_pickaxe", 0, ""));
        helper.assertTrue(spent.notice().key().endsWith("refused.player_week") && eager.count(Items.EMERALD) == 64
                        && eager.count(Items.IRON_INGOT) == 3,
                "the player's weekly cap: " + spent.notice());
        one.close();
        busy.close();
        tired.close();
        eager.close();
        helper.succeed();
    }

    /** Uses up a week's cap with requests that are made and collected at once. */
    private static void exhaust(net.minecraft.server.level.ServerLevel level, RequestBook book, UUID villager, UUID player, int times) {
        long now = level.getGameTime();
        var wide = new com.devscafe.citymustgrow.core.request.RequestRules.Limits(1000, 1000, 1000, 1000);
        for (int i = 0; i < times; i++) {
            var who = villager != null ? villager : UUID.randomUUID();
            var by = player != null ? player : UUID.randomUUID();
            var request = book.place(who, by, IRON_PICKAXE, 0, 5, i, Optional.empty(), 0, now, 0, wide);
            book.collect(request.id(), who, by, now);
        }
    }

    /** Forged or malformed payloads are refused without taking or giving anything. */
    /** A use on a villager opens its card; from the card the player asks for its requests, and only of that villager. */
    static void aVillagersCardOpensItsRequests(GameTestHelper helper) {
        var fixture = Fixture.create(helper, 2);
        var mod = CityMustGrow.running().orElseThrow();

        fixture.player.connection.handleInteract(net.minecraft.network.protocol.game.ServerboundInteractPacket
                .createInteractionPacket(fixture.villager(), false, InteractionHand.MAIN_HAND));
        var card = mod.cards().showing(fixture.player());
        boolean wrongOne = mod.onVillagerAsk(fixture.player(),
                new VillagerAsk(fixture.villager().getId() + 1, VillagerAsk.What.REQUESTS));
        fixture.player.connection.handleInteract(net.minecraft.network.protocol.game.ServerboundInteractPacket
                .createInteractionPacket(fixture.villager(), false, InteractionHand.MAIN_HAND));
        boolean asked = mod.onVillagerAsk(fixture.player(), new VillagerAsk(fixture.villager().getId(), VillagerAsk.What.REQUESTS));
        boolean opened = mod.requests().showing(fixture.player()).isPresent();

        fixture.close();
        helper.assertTrue(card.map(VillagerCard::requests).orElse(false)
                        && card.get().profession().equals("minecraft:toolsmith") && card.get().level() == 2,
                "a use on a toolsmith opens its card, which offers its requests: " + card);
        helper.assertTrue(!wrongOne, "an ask of another entity than the card's is refused");
        helper.assertTrue(asked && opened, "asking for its requests from the card opens them");
        helper.succeed();
    }

    static void aForgedRequestPayloadIsRejected(GameTestHelper helper) {
        var level = helper.getLevel();
        var fixture = Fixture.create(helper, 3);
        var stranger = Fixture.create(helper, 3);
        fixture.give(Items.IRON_INGOT, 3);
        fixture.give(Items.STICK, 2);
        fixture.give(Items.DIAMOND, 8);
        fixture.give(Items.EMERALD, 64);
        stranger.give(Items.IRON_INGOT, 3);
        stranger.give(Items.STICK, 2);
        stranger.give(Items.EMERALD, 64);

        // Acting with no screen open, or from afar, is answered with a closed screen.
        helper.assertTrue(!fixture.act(RequestAction.place("minecraft:iron_pickaxe", 0, "")).open(), "no screen open: closed");
        fixture.open();
        stranger.open();
        var theirs = stranger.act(RequestAction.place("minecraft:iron_pickaxe", 0, ""));
        helper.assertTrue(theirs.notice().done(), "the stranger orders a pickaxe: " + theirs.notice());
        long strangersDelivery = theirs.deliveries().getFirst().id();

        String[][] forged = {
                {"minecraft:bedrock", "0", ""},
                {"minecraft:iron_sword", "0", ""},
                {"minecraft:diamond_pickaxe", "0", ""},
                {"NOT a valid id!", "0", ""},
                {"", "0", ""},
                {"minecraft:iron_pickaxe", "99", ""},
                {"minecraft:iron_pickaxe", "-1", ""},
                {"minecraft:iron_pickaxe", "0", "minecraft:mending"},
                {"minecraft:iron_pickaxe", "0", "minecraft:sharpness"},
                {"minecraft:iron_pickaxe", "0", "garbage with spaces"},
        };
        for (var attempt : forged) {
            var answer = fixture.act(RequestAction.place(attempt[0], Integer.parseInt(attempt[1]), attempt[2]));
            helper.assertTrue(answer.notice().present() && !answer.notice().done(), "forged " + String.join("|", attempt)
                    + " must be refused, got " + answer.notice());
            helper.assertTrue(fixture.count(Items.IRON_INGOT) == 3 && fixture.count(Items.STICK) == 2 && fixture.count(Items.DIAMOND) == 8
                            && fixture.count(Items.EMERALD) == 64 && answer.deliveries().isEmpty(),
                    "a refused request takes nothing and queues nothing: " + String.join("|", attempt));
        }
        // Collecting what is not yours, or what does not exist.
        for (long id : new long[] {strangersDelivery, 987_654L, -1L, 0L}) {
            var answer = fixture.act(RequestAction.collect(id));
            helper.assertTrue(answer.notice().key().endsWith("refused.not_yours") && fixture.count(Items.IRON_PICKAXE) == 0,
                    "collecting " + id + " must be refused, got " + answer.notice());
        }
        helper.assertTrue(Requests.waiting(level, stranger.villager.getUUID(), stranger.player.getUUID()).size() == 1,
                "the stranger's delivery is untouched");

        // Without the materials or the fee, nothing is made.
        var poor = Fixture.create(helper, 3);
        poor.give(Items.IRON_INGOT, 3);
        poor.give(Items.EMERALD, 64);
        poor.open();
        var noSticks = poor.act(RequestAction.place("minecraft:iron_pickaxe", 0, ""));
        helper.assertTrue(noSticks.notice().key().endsWith("refused.missing_materials") && poor.count(Items.EMERALD) == 64,
                "missing materials: " + noSticks.notice());
        var broke = Fixture.create(helper, 3);
        broke.give(Items.IRON_INGOT, 3);
        broke.give(Items.STICK, 2);
        broke.open();
        var noFee = broke.act(RequestAction.place("minecraft:iron_pickaxe", 0, ""));
        helper.assertTrue(noFee.notice().key().endsWith("refused.cannot_afford") && broke.count(Items.IRON_INGOT) == 3
                        && broke.count(Items.STICK) == 2,
                "cannot afford the fee: " + noFee.notice());
        broke.close();

        // Walking away closes the screen: no order from afar.
        fixture.player.snapTo(fixture.player.getX() + 40, fixture.player.getY(), fixture.player.getZ());
        helper.assertTrue(!fixture.act(RequestAction.place("minecraft:iron_pickaxe", 0, "")).open()
                && fixture.count(Items.IRON_INGOT) == 3 && fixture.state().isEmpty(), "out of reach: closed, nothing taken");
        fixture.close();
        stranger.close();
        poor.close();
        helper.succeed();
    }

    private static ItemEnchantments enchantments(ItemStack stack) {
        return stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
    }

    /** A villager of a level, a connected player next to them. */
    private record Fixture(GameTestHelper helper, Villager villager, ServerPlayer player) {

        static Fixture create(GameTestHelper helper, int level) {
            BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                    .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
            requests().limitActions(new OrderLimiter.Rate(1_000_000, 1));
            var villager = helper.spawn(EntityType.VILLAGER, AT.above().east(2));
            villager.setNoAi(true);
            var profession = helper.getLevel().registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION)
                    .getOrThrow(VillagerProfession.TOOLSMITH);
            villager.setVillagerData(villager.getVillagerData().withProfession(profession).withLevel(level));
            var player = connectPlayer(helper);
            var at = helper.absolutePos(AT.above());
            player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            return new Fixture(helper, villager, player);
        }

        private static Requests requests() {
            return CityMustGrow.running().orElseThrow().requests();
        }

        private static ServerPlayer connectPlayer(GameTestHelper helper) {
            var server = helper.getLevel().getServer();
            var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "request-tester"), false);
            var player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
            var connection = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(connection);
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
            player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
            player.setGameMode(GameType.SURVIVAL);
            return player;
        }

        /** The use hook both loaders forward, sneaking or not, with a plain book in hand or not. */
        InteractionResult use(boolean sneaking, boolean withBook) {
            var kept = player.getMainHandItem();
            player.setShiftKeyDown(sneaking);
            player.setItemInHand(InteractionHand.MAIN_HAND, withBook ? new ItemStack(Items.BOOK) : ItemStack.EMPTY);
            var result = CityMustGrow.running().orElseThrow().requests().onEntityUse(player, InteractionHand.MAIN_HAND, villager);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, kept);
            return result;
        }

        void open() {
            if (use(true, true) != InteractionResult.SUCCESS) {
                throw helper.assertionException(Component.literal("sneak + use with a book should open the requests"));
            }
        }

        Optional<RequestState> state() {
            return requests().showing(player);
        }

        /** An action as the client sends it (any content: a cheating client may send anything). */
        RequestState act(RequestAction action) {
            return requests().onAction(player, action);
        }

        void close() {
            requests().onClose(player);
        }

        void give(Item item, int count) {
            var remaining = count;
            while (remaining > 0) {
                int stack = Math.min(remaining, item.getDefaultMaxStackSize());
                player.getInventory().add(new ItemStack(item, stack));
                remaining -= stack;
            }
        }

        long count(Item item) {
            return player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.is(item)).mapToLong(ItemStack::getCount).sum();
        }

        ItemStack find(Item item) {
            return player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.is(item)).findFirst().orElse(ItemStack.EMPTY);
        }
    }
}
