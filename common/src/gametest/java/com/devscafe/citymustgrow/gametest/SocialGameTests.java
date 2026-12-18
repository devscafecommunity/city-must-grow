package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.social.SocialSavedData;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.social.Conversation.Topic;
import com.devscafe.citymustgrow.core.social.Deed;
import com.devscafe.citymustgrow.core.social.Favour;
import com.devscafe.citymustgrow.core.social.Gesture;
import com.devscafe.citymustgrow.core.social.Memory;
import com.devscafe.citymustgrow.core.social.Temper;
import com.devscafe.citymustgrow.core.social.Tastes;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.VillagerAsk;
import com.devscafe.citymustgrow.protocol.VillagerCard;
import com.devscafe.citymustgrow.protocol.VillagerSays;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * The player and a village's people (decision conversas-e-relacoes): the card tells how they stand,
 * talk is answered by topic, a gift after their tastes raises the relation and what is no gift is
 * not taken, a favour's things go to the village's stock, and a blow is remembered by the family.
 */
final class SocialGameTests {

    private static final BlockPos AT = new BlockPos(8, 1, 5);
    private static final ResourceId TOOLSMITH = ResourceId.parse("minecraft:toolsmith");
    private static final ResourceId PLANKS = ResourceId.parse("minecraft:oak_planks");

    private SocialGameTests() {
    }

    static void aVillagerTalksTakesGiftsAndRemembers(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
        var level = helper.getLevel();
        var mod = CityMustGrow.running().orElseThrow();
        var social = mod.social();
        var villager = helper.spawn(EntityType.VILLAGER, AT.above().east(2));
        villager.setNoAi(true);
        villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess()
                .lookupOrThrow(Registries.VILLAGER_PROFESSION).getOrThrow(VillagerProfession.TOOLSMITH)).withLevel(2));
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(AT)), Landscape.PLAINS), "Conversa Boa",
                level.getSeed(), level.getGameTime());
        var person = village.census().arrive(village.day());
        var spouse = village.census().arrive(village.day());
        village.census().marry(person.id(), spouse.id());
        village.census().bind(person.id(), villager.getUUID());
        villages(helper).save(village);
        garrisoned(helper, village);
        var player = connect(helper);

        player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(villager, false, InteractionHand.MAIN_HAND));
        var card = mod.cards().showing(player);
        boolean talked = mod.onVillagerAsk(player, new VillagerAsk(villager.getId(), VillagerAsk.What.NEWS));
        var rumours = social.talk(player, villager, Topic.RUMOURS);
        var family = social.talk(player, villager, Topic.FAMILY);
        var work = social.talk(player, villager, Topic.WORK);

        // What is no gift is not taken.
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 5));
        var refused = social.give(player, villager);
        int dirt = player.getMainHandItem().getCount();
        // The kind they love, one at a time.
        var tastes = Tastes.of(person.id(), Optional.of(TOOLSMITH));
        var loved = tastes.loved().items().stream().sorted().findFirst().orElseThrow();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getValue(
                Identifier.fromNamespaceAndPath(loved.namespace(), loved.path())), 3));
        var thanked = social.give(player, villager);
        int left = player.getMainHandItem().getCount();

        // A favour: as much of what it asked as it asked, into the village's stock.
        var acquaintances = VillagerSocial.acquaintances(level, village);
        acquaintances.ask(person.id(), player.getUUID(), new Favour(PLANKS, 10, 0, village.day()));
        long before = village.stockpile().amount(PLANKS);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_PLANKS, 64));
        var done = social.give(player, villager);
        int planks = player.getMainHandItem().getCount();
        long stocked = village.stockpile().amount(PLANKS) - before;
        int afterFavour = acquaintances.of(person.id(), player.getUUID()).value();

        // A blow is remembered, by the spouse too.
        social.harmed(village, player, villager, false);
        int afterBlow = acquaintances.of(person.id(), player.getUUID()).value();
        int spouseAfter = acquaintances.of(spouse.id(), player.getUUID()).value();

        mod.cards().onClose(player);
        player.connection.disconnect(net.minecraft.network.chat.Component.literal("done"));
        villages(helper).remove(village.id());
        villager.discard();

        helper.assertTrue(card.filter(VillagerCard::known).isPresent() && card.get().relation() == 0
                && card.get().band().equals("neutral"), "the card of someone of the census tells how they stand: " + card);
        helper.assertTrue(talked, "asking about the news from the card is answered");
        helper.assertTrue(rumours.map(VillagerSays::line).filter(line -> line.key().startsWith("citymustgrow.talk.rumours.stranger."))
                .isPresent(), "a stranger hears no rumours: " + rumours);
        helper.assertTrue(family.filter(says -> says.line().key().startsWith("citymustgrow.talk.family.married.")
                        && says.line().args().getFirst().value().equals(spouse.fullName())).isPresent(),
                "they tell of their spouse: " + family);
        // The trade's own words, or a novice's or master's words that name it.
        helper.assertTrue(work.filter(says -> says.line().key().startsWith("citymustgrow.talk.work.minecraft.toolsmith.")
                || (says.line().key().startsWith("citymustgrow.talk.work.novice.") || says.line().key().startsWith("citymustgrow.talk.work.master."))
                && says.line().args().getFirst().value().equals("minecraft:toolsmith")).isPresent(),
                "they tell of their trade: " + work);
        helper.assertTrue(refused.filter(says -> says.line().key().startsWith("citymustgrow.talk.gift.refused.")).isPresent()
                && dirt == 5, "dirt is no gift, and is not taken: " + refused + ", " + dirt + " left");
        helper.assertTrue(thanked.filter(says -> says.line().key().startsWith("citymustgrow.talk.gift.loved.")
                && says.relation() == 1 + Tastes.LOVED).isPresent() && left == 2,
                "what they love is taken one at a time and raises the relation: " + thanked + ", " + left + " left");
        helper.assertTrue(done.filter(says -> says.line().key().startsWith("citymustgrow.talk.favour.done.")).isPresent()
                && planks == 54 && stocked == 10 && afterFavour == 1 + Tastes.LOVED + Deed.FAVOUR,
                "the favour takes the ten planks it asked into the stock: " + done + ", " + planks + " left, " + stocked
                        + " stocked, relation " + afterFavour);
        helper.assertTrue(afterBlow == afterFavour + Deed.HURT.toPerson() && spouseAfter == Deed.HURT.toKin(),
                "a blow is remembered by them (" + afterBlow + ") and their spouse (" + spouseAfter + ")");
        helper.succeed();
    }

    /**
     * The interactions beyond talk (decision conversas-e-relacoes, interactions): a gesture is taken
     * after the person's temper and counts once a day; they speak of the others of the village (their
     * spouse here); a blow is remembered by them and their family, and what they remember is saved
     * with the relations.
     */
    static void aVillagerTakesGesturesTalksOfOthersAndRemembers(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
        var level = helper.getLevel();
        var mod = CityMustGrow.running().orElseThrow();
        var social = mod.social();
        var villager = helper.spawn(EntityType.VILLAGER, AT.above().east(2));
        villager.setNoAi(true);
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(AT)), Landscape.PLAINS), "Gestos Largos",
                level.getSeed(), level.getGameTime());
        var person = village.census().arrive(village.day());
        var spouse = village.census().arrive(village.day());
        village.census().marry(person.id(), spouse.id());
        village.census().bind(person.id(), villager.getUUID());
        villages(helper).save(village);
        garrisoned(helper, village);
        var player = connect(helper);

        player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(villager, false, InteractionHand.MAIN_HAND));
        boolean asked = mod.onVillagerAsk(player, new VillagerAsk(villager.getId(), VillagerAsk.What.COMPLIMENT));
        var acquaintances = VillagerSocial.acquaintances(level, village);
        int afterCompliment = acquaintances.of(person.id(), player.getUUID()).value();
        var again = social.gesture(player, villager, Gesture.JOKE);
        int afterAgain = acquaintances.of(person.id(), player.getUUID()).value();
        var people = social.talk(player, villager, Topic.PEOPLE);
        social.harmed(village, player, villager, false);
        var remembered = acquaintances.ties(person.id(), player.getUUID()).memory();
        var spouseRemembers = acquaintances.ties(spouse.id(), player.getUUID()).memory();

        // What they remember is saved with the relations.
        var saved = SocialSavedData.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,
                level.getDataStorage().computeIfAbsent(SocialSavedData.TYPE)).getOrThrow();
        var loaded = SocialSavedData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow();
        var reloaded = loaded.of(village.id()).ties(person.id(), player.getUUID());

        mod.cards().onClose(player);
        player.connection.disconnect(net.minecraft.network.chat.Component.literal("done"));
        villages(helper).remove(village.id());
        villager.discard();

        int expected = switch (Temper.of(person.id())) {
            case CHEERFUL, CHATTY -> 3;
            case GRUFF -> 1;
            case SHY -> 4;
            case WISE -> 2;
        };
        helper.assertTrue(asked && afterCompliment == expected,
                "a compliment from the card is taken after their temper (" + Temper.of(person.id()) + "): " + afterCompliment);
        helper.assertTrue(again.filter(says -> says.line().key().startsWith("citymustgrow.act.again.")).isPresent()
                && afterAgain == afterCompliment, "one gesture a day counts: " + again + ", " + afterAgain);
        helper.assertTrue(people.filter(says -> says.line().key().startsWith("citymustgrow.talk.people.")
                && says.line().args().getFirst().value().equals(spouse.given())).isPresent(),
                "they speak of the others of the village, their spouse here: " + people);
        helper.assertTrue(remembered.filter(memory -> memory.kind() == Memory.Kind.HURT).isPresent()
                        && spouseRemembers.filter(memory -> memory.kind() == Memory.Kind.KIN_HURT).isPresent(),
                "a blow is remembered by them and their family: " + remembered + ", " + spouseRemembers);
        helper.assertTrue(reloaded.equals(acquaintances.ties(person.id(), player.getUUID())),
                "what they remember is saved: " + reloaded);
        helper.succeed();
    }

    private static ServerPlayer connect(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "social-tester"), false);
        var player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        player.setGameMode(GameType.SURVIVAL);
        var at = helper.absolutePos(AT.above());
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }
}
