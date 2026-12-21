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
import com.devscafe.citymustgrow.core.social.Courtship;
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
import com.devscafe.citymustgrow.common.actor.Actor;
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
        var villager = GameTestSupport.townsfolk(helper, AT.above().east(2));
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
        acquaintances.spread(village.census(), village.day() + 1);
        int spouseNextDay = acquaintances.of(spouse.id(), player.getUUID()).value();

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
        helper.assertTrue(afterBlow == afterFavour + Deed.HURT.toPerson() && spouseAfter == 0
                        && spouseNextDay == Deed.HURT.toKin() / 2,
                "a blow is known by them at once (" + afterBlow + "); their spouse, who did not see it, hears of it the next day ("
                        + spouseAfter + ", then " + spouseNextDay + ")");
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
        var villager = GameTestSupport.townsfolk(helper, AT.above().east(2));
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
        // The spouse, who did not see it, hears of it the next day.
        acquaintances.spread(village.census(), village.day() + 1);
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

    /**
     * Marriage (decision vida-social-e-gente-propria §3): a proposal before the courtship is ripe is
     * turned down; ripe, with a confidant and the dowry in the pack, it is a wedding: the emeralds go to
     * the village's stock, the census has the player as the spouse (no longer single for the village),
     * and the family thinks the better of the player.
     */
    static void aPlayerWhoCourtedLongEnoughMarriesWithTheDowry(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
        var level = helper.getLevel();
        var mod = CityMustGrow.running().orElseThrow();
        var social = mod.social();
        var villager = GameTestSupport.townsfolk(helper, AT.above().east(2));
        villager.setNoAi(true);
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(AT)), Landscape.PLAINS), "Boda Velha",
                level.getSeed(), level.getGameTime());
        var mother = village.census().arrive(village.day() - 9_000);
        var bride = village.census().arrive(village.day() - 9_000);
        village.census().bind(bride.id(), villager.getUUID());
        villages(helper).save(village);
        garrisoned(helper, village);
        var player = connect(helper);
        var data = level.getDataStorage().computeIfAbsent(SocialSavedData.TYPE);
        var acquaintances = data.of(village.id());
        acquaintances.moved(bride.id(), player.getUUID(), 90);
        long day = village.day();

        data.setHeart(player.getUUID(), new Courtship.Heart(Optional.of(new Courtship(village.id(), bride.id(), 40, -1, day)),
                Optional.empty()));
        var early = social.propose(player, villager);
        data.setHeart(player.getUUID(), new Courtship.Heart(Optional.of(new Courtship(village.id(), bride.id(), Courtship.RIPE, -1, day)),
                Optional.empty()));
        var noDowry = social.propose(player, villager);
        player.getInventory().add(new ItemStack(Items.EMERALD, 10));
        long stockBefore = village.stockpile().amount(ResourceId.parse("minecraft:emerald"));
        var wedding = social.propose(player, villager);
        var spouse = village.census().find(bride.id()).flatMap(com.devscafe.citymustgrow.core.village.Inhabitant::spouse);
        int emeraldsLeft = player.getInventory().countItem(Items.EMERALD);
        long stocked = village.stockpile().amount(ResourceId.parse("minecraft:emerald")) - stockBefore;
        var heart = data.heart(player.getUUID());
        var registered = village.census().weddingOf(bride.id());

        player.connection.disconnect(net.minecraft.network.chat.Component.literal("done"));
        villages(helper).remove(village.id());
        villager.discard();

        helper.assertTrue(early.filter(says -> says.line().key().startsWith("citymustgrow.court.propose.early.")).isPresent(),
                "a courtship not ripe is not a wedding: " + early);
        // A bride of a humble house (no office in it) asks for the feast instead; with the dowry it is noble either way.
        helper.assertTrue(noDowry.filter(says -> says.line().key().startsWith("citymustgrow.court.propose.dowry.")
                        || says.line().key().startsWith("citymustgrow.court.propose.feast.")).isPresent(),
                "no dowry, no wedding: " + noDowry);
        helper.assertTrue(wedding.filter(says -> says.line().key().startsWith("citymustgrow.court.propose.yes.")).isPresent()
                        && spouse.filter(id -> id.value().equals(player.getUUID())).isPresent(),
                "ripe, a confidant, the dowry: they are wed: " + wedding + ", spouse " + spouse);
        helper.assertTrue(emeraldsLeft == 2 && stocked == Courtship.DOWRY, "the dowry goes to the village's stock: " + emeraldsLeft
                + " left, " + stocked + " stocked");
        helper.assertTrue(heart.courting().isEmpty() && heart.married().filter(wed -> wed.spouse().equals(bride.id())
                        && wed.kind() == com.devscafe.citymustgrow.core.village.Wedding.Kind.NOBLE).isPresent(),
                "the player is married now, a noble marriage: " + heart);
        helper.assertTrue(registered.filter(wed -> wed.outsider() && wed.kind() == com.devscafe.citymustgrow.core.village.Wedding.Kind.NOBLE)
                .isPresent(), "the village's register has the marriage: " + registered);
        helper.succeed();
    }

    /**
     * The player's spouse (decision vida-social-e-gente-propria §8.8) speaks of the marriage by its
     * kind and how it fares: married by arrangement, fond enough of the player for it to have grown
     * into love, they say so when asked of the family.
     */
    static void aPlayersSpouseSpeaksOfTheMarriageByItsKindAndTale(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
        var level = helper.getLevel();
        var social = CityMustGrow.running().orElseThrow().social();
        var villager = GameTestSupport.townsfolk(helper, AT.above().east(2));
        villager.setNoAi(true);
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(AT)), Landscape.PLAINS), "Boda Arranjada",
                level.getSeed(), level.getGameTime());
        var spouse = village.census().arrive(village.day() - 9_000);
        village.census().bind(spouse.id(), villager.getUUID());
        villages(helper).save(village);
        garrisoned(helper, village);
        var player = connect(helper);
        var data = level.getDataStorage().computeIfAbsent(SocialSavedData.TYPE);
        long day = village.day();
        village.census().wedOutsider(spouse.id(), new com.devscafe.citymustgrow.core.village.InhabitantId(player.getUUID()),
                player.getName().getString(), com.devscafe.citymustgrow.core.village.Wedding.Kind.ARRANGED, day - 30, 60);
        data.setHeart(player.getUUID(), new Courtship.Heart(Optional.empty(), Optional.of(new Courtship.Marriage(village.id(), spouse.id(),
                day - 30, false, com.devscafe.citymustgrow.core.village.Wedding.Kind.ARRANGED))));
        var said = new java.util.ArrayList<String>();
        for (int i = 0; i < 12; i++) {
            village.markSimulatedUntil(village.simulatedUntil() + com.devscafe.citymustgrow.core.kernel.GameTime.TICKS_PER_DAY);
            social.talk(player, villager, Topic.FAMILY).ifPresent(says -> said.add(says.line().key()));
        }

        player.connection.disconnect(net.minecraft.network.chat.Component.literal("done"));
        villages(helper).remove(village.id());
        villager.discard();

        helper.assertTrue(said.size() == 12, "every talk is answered: " + said);
        helper.assertTrue(said.stream().allMatch(key -> key.startsWith("citymustgrow.talk.spouse.arranged.grew_fond.")
                        || key.startsWith("citymustgrow.talk.family.wed.") || key.startsWith("citymustgrow.talk.keepsake.")
                        || key.startsWith("citymustgrow.talk.busy.")),
                "an arranged spouse grown fond speaks of it, or of the family as before: " + said);
        helper.assertTrue(said.stream().anyMatch(key -> key.startsWith("citymustgrow.talk.spouse.arranged.grew_fond.")),
                "and mostly of how the love came: " + said);
        helper.succeed();
    }

    /**
     * {@code /citymustgrow debug social}: an operator reads a person, a player and a village, and
     * sets a relation and a conduct by hand.
     */
    static void anOperatorReadsAndSetsTheSocialLifeOfAVillage(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
        var level = helper.getLevel();
        var villager = GameTestSupport.townsfolk(helper, AT.above().east(2));
        villager.setNoAi(true);
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(AT)), Landscape.PLAINS), "Conversa Lida",
                level.getSeed(), level.getGameTime());
        var person = village.census().arrive(village.day());
        village.census().bind(person.id(), villager.getUUID());
        villages(helper).save(village);
        garrisoned(helper, village);
        var player = connect(helper);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withEntity(player)
                .withPosition(player.position());
        java.util.function.ToIntFunction<String> run = command -> {
            try {
                return level.getServer().getCommands().getDispatcher().execute(command, source);
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                throw helper.assertionException(net.minecraft.network.chat.Component.literal("/" + command + ": " + e.getMessage()));
            }
        };

        int set = run.applyAsInt("citymustgrow debug social set relation 50");
        int brave = run.applyAsInt("citymustgrow debug social set conduct valor 60");
        int read = run.applyAsInt("citymustgrow debug social");
        int playerLines = run.applyAsInt("citymustgrow debug social player");
        int villageLines = run.applyAsInt("citymustgrow debug social village");
        int noCourtship = run.applyAsInt("citymustgrow debug social set courtship 30");
        var social = VillagerSocial.social(level);
        int relation = social.of(village.id()).of(person.id(), player.getUUID()).value();
        var conduct = social.conduct(player.getUUID());

        player.connection.disconnect(net.minecraft.network.chat.Component.literal("done"));
        villages(helper).remove(village.id());
        villager.discard();

        helper.assertTrue(set == 1 && relation == 50, "the relation is set by hand: " + relation);
        helper.assertTrue(brave == 1 && conduct.valor() == 60 && conduct.generosity() == 0, "the valor is set by hand: " + conduct);
        helper.assertTrue(read == 6, "a person is read in six lines (who, bonds, village, relation, favour, memory), not " + read);
        helper.assertTrue(playerLines == 2 && villageLines >= 1, "a player and a village are read: " + playerLines + ", "
                + villageLines);
        helper.assertTrue(noCourtship == 0, "no courtship is set for one who courts no one");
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
