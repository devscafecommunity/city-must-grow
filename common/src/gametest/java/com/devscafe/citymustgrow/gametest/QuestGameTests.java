package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.info.VillageBoardBlocks;
import com.devscafe.citymustgrow.common.quest.Quests;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.quest.Effect;
import com.devscafe.citymustgrow.core.quest.Quest;
import com.devscafe.citymustgrow.core.quest.QuestOffer;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.QuestAct;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Missions in the world (decision missoes): taken at a person's card and settled there, taken at
 * the village board and given up from the journal; what settling and giving up do to relations,
 * conduct and the treasury.
 */
final class QuestGameTests {

    private static final BlockPos AT = new BlockPos(8, 1, 5);
    private static final ResourceId EMERALD = ResourceId.parse("emerald");
    private static final int TREASURY = 10;
    private static final int PEOPLE = 24;
    private static final int[][] AROUND = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}};

    private QuestGameTests() {
    }

    /** A village of {@link #PEOPLE} grown people with emeralds in its treasury, and a player standing in it. */
    private record Fixture(GameTestHelper helper, Village village, ServerPlayer player, Map<InhabitantId, Actor> bodies) {

        static Fixture create(GameTestHelper helper, String name) {
            BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                    .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
            var level = helper.getLevel();
            var village = Village.found(new VillageId(UUID.randomUUID()),
                    VillageSite.at(SettlementScanner.position(helper.absolutePos(AT)), Landscape.PLAINS), name, level.getSeed(),
                    level.getGameTime());
            for (int i = 0; i < PEOPLE; i++) {
                village.census().arrive(village.day());
            }
            village.stockpile().deposit(EMERALD, TREASURY);
            villages(helper).save(village);
            garrisoned(helper, village);
            return new Fixture(helper, village, connect(helper), new LinkedHashMap<>());
        }

        /** The body of {@code person}, made and bound the first time, standing still within reach. */
        Actor body(InhabitantId person) {
            return bodies.computeIfAbsent(person, id -> {
                // Round the player, within the reach of a use (three blocks).
                var around = AROUND[bodies.size() % AROUND.length];
                var actor = GameTestSupport.townsfolk(helper, AT.offset(around[0], 0, around[1]));
                actor.setNoAi(true);
                village.census().bind(id, actor.getUUID());
                villages(helper).save(village);
                return actor;
            });
        }

        /** Opens {@code person}'s card: as the server would send it. */
        java.util.Optional<com.devscafe.citymustgrow.protocol.VillagerCard> card(InhabitantId person) {
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(body(person), false,
                    InteractionHand.MAIN_HAND));
            return CityMustGrow.running().orElseThrow().cards().showing(player);
        }

        /** Opens {@code person}'s card and acts on it; whether the act did something. */
        boolean act(InhabitantId person, QuestAct.Action action, long quest, String key) {
            card(person);
            return CityMustGrow.running().orElseThrow().cards().onQuestAct(player, new QuestAct(action, body(person).getId(), quest, key));
        }

        int relation(InhabitantId person) {
            return VillagerSocial.social(helper.getLevel()).of(village.id()).of(person, player.getUUID()).value();
        }

        Conduct conduct() {
            return VillagerSocial.social(helper.getLevel()).conduct(player.getUUID());
        }

        int emeralds() {
            return player.getInventory().countItem(Items.EMERALD);
        }

        void close() {
            player.connection.disconnect(Component.literal("done"));
            bodies.values().forEach(Actor::discard);
            villages(helper).remove(village.id());
        }
    }

    /**
     * The first mission the village offers is taken at its giver's card, every step waiting on
     * someone is asked about at their card, and it is settled with the giver by its first way to end:
     * the giver stands as that way says, the player shows what it says, and the treasury pays.
     */
    static void aMissionIsTakenAskedAboutAndSettledAtTheCards(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Vila das Querelas");
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        var offers = PeopleQuests.of(mod.quests().board(level, fixture.village()));
        if (offers.isEmpty()) {
            fixture.close();
            throw helper.assertionException(Component.literal("a village of " + PEOPLE + " should offer a mission"));
        }
        var offer = offers.getFirst();
        int before = fixture.relation(offer.giver());
        var conductBefore = fixture.conduct();
        var first = Quests.SOURCES.stream().filter(source -> source.id().equals(offer.source())).findFirst().orElseThrow()
                .plan(offer, person -> "").choices().getFirst();

        boolean notFromAnother = offer.roles().values().stream().filter(person -> !person.equals(offer.giver())).findFirst()
                .map(other -> !fixture.act(other, QuestAct.Action.ACCEPT, 0, offer.origin())).orElse(true);
        boolean taken = fixture.act(offer.giver(), QuestAct.Action.ACCEPT, 0, offer.origin());
        var log = Quests.data(level).log();
        var quest = log.active(fixture.player().getUUID()).stream().filter(found -> found.origin().equals(offer.origin()))
                .findFirst();
        boolean offeredAgain = mod.quests().board(level, fixture.village()).stream().anyMatch(o -> o.origin().equals(offer.origin()));
        long id = quest.map(Quest::id).orElse(-1L);
        boolean settledEarly = fixture.act(offer.giver(), QuestAct.Action.CHOOSE, id, first.key());
        int asked = 0;
        for (var person : offer.roles().values().stream().distinct().toList()) {
            while (fixture.act(person, QuestAct.Action.ASK, id, "")) {
                asked++;
            }
        }
        var card = fixture.card(offer.giver());
        boolean settled = fixture.act(offer.giver(), QuestAct.Action.CHOOSE, id, first.key());
        var after = log.find(id);
        int expected = first.effects().stream().filter(Effect.Relation.class::isInstance).map(Effect.Relation.class::cast)
                .filter(effect -> effect.role().equals(QuestOffer.GIVER)).mapToInt(Effect.Relation::delta).sum();
        int paid = first.effects().stream().filter(Effect.Emeralds.class::isInstance).map(Effect.Emeralds.class::cast)
                .mapToInt(Effect.Emeralds::count).sum();
        int relation = fixture.relation(offer.giver());
        int emeralds = fixture.emeralds();
        long treasury = fixture.village().stockpile().amount(EMERALD);
        var conduct = fixture.conduct();
        fixture.close();

        helper.assertTrue(notFromAnother, "a mission is taken from its giver only");
        helper.assertTrue(taken && quest.isPresent(), "the mission is taken at the giver's card");
        helper.assertTrue(!offeredAgain, "a mission taken is no longer offered");
        helper.assertTrue(!settledEarly, "a mission is not settled before everyone was heard");
        helper.assertTrue(asked >= 2, "each step waiting on someone is asked about at their card: " + asked);
        helper.assertTrue(card.map(shown -> shown.quests().stream().anyMatch(view -> view.id() == id && !view.choices().isEmpty()))
                .orElse(false), "the giver's card offers the ways to end it once everyone was heard");
        helper.assertTrue(settled && after.map(Quest::state).orElse(null) == Quest.State.DONE, "the mission is settled by its first way");
        helper.assertTrue(relation - before == expected, "the giver stands as the way says: " + before + " -> " + relation
                + ", expected " + expected);
        helper.assertTrue(emeralds == paid && treasury == TREASURY - paid, "the treasury pays " + paid + ": player " + emeralds
                + ", treasury " + treasury);
        helper.assertTrue(!conduct.equals(conductBefore), "the player showed something of themselves: " + conduct);
        helper.succeed();
    }

    /**
     * At the village board the player reads what the village offers and takes one; the journal has
     * it; giving it up from the journal costs honesty and the giver's regard.
     */
    static void aMissionIsTakenAtTheBoardAndGivenUpFromTheJournal(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Vila do Quadro");
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        var board = AT.east(3);
        helper.setBlock(board, VillageBoardBlocks.block());
        mod.onBoardUse(fixture.player(), helper.absolutePos(board));
        var offers = PeopleQuests.of(mod.quests().board(level, fixture.village()));
        boolean any = !offers.isEmpty();
        var offer = any ? offers.getFirst() : null;
        int before = any ? fixture.relation(offer.giver()) : 0;
        if (any) {
            mod.onQuestAct(fixture.player(), new QuestAct(QuestAct.Action.ACCEPT, QuestAct.BOARD_ENTITY, 0, offer.origin()));
        }
        var log = Quests.data(level).log();
        var quest = any ? log.active(fixture.player().getUUID()).stream().filter(found -> found.origin().equals(offer.origin()))
                .findFirst() : java.util.Optional.<Quest>empty();
        var journal = mod.quests().journal(fixture.player(), level);
        quest.ifPresent(found -> mod.onQuestAct(fixture.player(), new QuestAct(QuestAct.Action.ABANDON, QuestAct.BOARD_ENTITY,
                found.id(), "")));
        var after = quest.flatMap(found -> log.find(found.id()));
        int relation = any ? fixture.relation(offer.giver()) : 0;
        var conduct = fixture.conduct();
        fixture.close();

        helper.assertTrue(any, "the village offers a mission at its board");
        helper.assertTrue(quest.isPresent(), "the mission is taken at the board");
        helper.assertTrue(journal.quests().stream().anyMatch(view -> view.id() == quest.get().id()), "the journal has it");
        helper.assertTrue(after.map(Quest::state).orElse(null) == Quest.State.FAILED, "given up, it failed");
        helper.assertTrue(relation - before == -5 && conduct.honesty() < 0, "giving up costs the giver's regard and honesty: "
                + before + " -> " + relation + ", " + conduct);
        helper.succeed();
    }

    private static ServerPlayer connect(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "quest-tester"), false);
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
