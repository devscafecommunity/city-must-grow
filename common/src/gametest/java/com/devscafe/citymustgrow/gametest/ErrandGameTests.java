package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.bandit.BanditSavedData;
import com.devscafe.citymustgrow.common.bandit.Bandits;
import com.devscafe.citymustgrow.common.chronicle.ChronicleSavedData;
import com.devscafe.citymustgrow.common.quest.QuestLeads;
import com.devscafe.citymustgrow.common.quest.QuestLetters;
import com.devscafe.citymustgrow.common.quest.QuestMarks;
import com.devscafe.citymustgrow.common.quest.Quests;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.bandit.HutSites;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.quest.ErrandSource;
import com.devscafe.citymustgrow.core.quest.FamineErrand;
import com.devscafe.citymustgrow.core.quest.HideoutErrand;
import com.devscafe.citymustgrow.core.quest.HuntErrand;
import com.devscafe.citymustgrow.core.quest.Lead;
import com.devscafe.citymustgrow.core.quest.LetterErrand;
import com.devscafe.citymustgrow.core.quest.Quest;
import com.devscafe.citymustgrow.core.quest.QuestContext;
import com.devscafe.citymustgrow.core.quest.QuestOffer;
import com.devscafe.citymustgrow.core.quest.TaleErrand;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import com.devscafe.citymustgrow.protocol.QuestAct;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/**
 * The errands out in the world (decision missoes §11): food brought to the giver's card, monsters
 * killed round the village counted one by one, a letter carried into the neighbour village, a
 * hideout found cleared on its site (and a site no hut can stand on failing the bounty), the spot of
 * a traveller's tale reached; what settling each gives, and the chronicle's line of it.
 */
final class ErrandGameTests {

    private static final BlockPos AT = new BlockPos(8, 1, 5);
    private static final ResourceId EMERALD = ResourceId.parse("emerald");
    private static final int TREASURY = 20;
    private static final int PEOPLE = 8;
    private static final int[][] AROUND = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}};

    private ErrandGameTests() {
    }

    /** A village with emeralds in its treasury, and a player standing in it. */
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
            return new Fixture(helper, village, connect(helper, name), new LinkedHashMap<>());
        }

        ServerLevel level() {
            return helper.getLevel();
        }

        Quests quests() {
            return CityMustGrow.running().orElseThrow().quests();
        }

        Position center() {
            return ErrandGameTests.center(village);
        }

        /** The errand of {@code errand}'s kind that {@code leads} make here, taken by the player. */
        Quest take(ErrandSource source, List<Lead> leads) {
            long day = Quests.today(level());
            var context = new QuestContext(village.id(), QuestContext.grown(village.census().livingPeople(), day), day, center(), leads);
            var offer = source.offers(context, SimRandom.seeded(day)).getFirst();
            return taken(offer);
        }

        Quest taken(QuestOffer offer) {
            if (!quests().take(player, level(), village, offer)) {
                throw helper.assertionException(Component.literal("the errand " + offer.origin() + " should be taken"));
            }
            return Quests.data(level()).log().active(player.getUUID()).stream().filter(found -> found.origin().equals(offer.origin()))
                    .findFirst().orElseThrow();
        }

        Quest now(Quest quest) {
            return Quests.data(level()).log().find(quest.id()).orElseThrow();
        }

        Actor body(InhabitantId person) {
            return bodies.computeIfAbsent(person, id -> {
                var around = AROUND[bodies.size() % AROUND.length];
                var actor = GameTestSupport.townsfolk(helper, AT.offset(around[0], 0, around[1]));
                actor.setNoAi(true);
                village.census().bind(id, actor.getUUID());
                villages(helper).save(village);
                return actor;
            });
        }

        boolean act(InhabitantId person, QuestAct.Action action, long quest, String key) {
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(body(person), false, InteractionHand.MAIN_HAND));
            return CityMustGrow.running().orElseThrow().cards().onQuestAct(player, new QuestAct(action, body(person).getId(), quest, key));
        }

        boolean settle(Quest quest, String choice) {
            return act(quest.giver(), QuestAct.Action.CHOOSE, quest.id(), choice);
        }

        int relation(InhabitantId person) {
            return VillagerSocial.social(level()).of(village.id()).of(person, player.getUUID()).value();
        }

        void standAt(Position at) {
            player.snapTo(at.x() + 0.5, player.getY(), at.z() + 0.5);
        }

        void look() {
            CityMustGrow.running().orElseThrow().questDeeds().look(player);
        }

        boolean chronicled(String key) {
            return villages(helper).find(village.id()).orElseThrow().life().chronicle().entries().stream()
                    .anyMatch(entry -> entry.key().equals(key));
        }

        void close() {
            Quests.data(level()).log().active(player.getUUID()).forEach(quest -> Quests.data(level()).log()
                    .abandon(player.getUUID(), quest.id(), Quests.today(level())));
            level().getServer().getPlayerList().remove(player);
            bodies.values().forEach(Actor::discard);
            villages(helper).remove(village.id());
        }
    }

    /** The village's center as missions read it. */
    private static Position center(Village village) {
        var center = village.site().center();
        return new Position(center.x(), center.y(), center.z());
    }

    /**
     * A hungry village asks for food: asked with too little, the giver says what is missing and the
     * step waits; with enough, the food goes from the player's pack into the village's store; given
     * away, the giver is grateful and the village writes it down.
     */
    static void aHungryVillageIsBroughtFoodAtTheGiversCard(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Vila da Fome");
        try {
            var village = fixture.village();
            village.life().hungryDay();
            villages(helper).save(village);
            var offers = fixture.quests().offers(fixture.level(), village, FamineErrand.ID);
            helper.assertTrue(offers.size() == 1, "a hungry village asks for food: " + offers);
            var quest = fixture.taken(offers.getFirst());
            var food = BuiltInRegistries.ITEM.getValue(Identifier.parse(quest.twist()));
            var resource = ResourceId.parse(quest.twist());
            long stored = village.stockpile().amount(resource);
            int before = fixture.relation(quest.giver());

            fixture.player().getInventory().add(new ItemStack(food, FamineErrand.COUNT - 1));
            fixture.act(quest.giver(), QuestAct.Action.ASK, quest.id(), "");
            helper.assertTrue(!fixture.now(quest).done(0), "too little food is not taken");
            helper.assertTrue(fixture.player().getInventory().countItem(food) == FamineErrand.COUNT - 1, "nor a crumb of it");

            fixture.player().getInventory().add(new ItemStack(food, 3));
            fixture.act(quest.giver(), QuestAct.Action.ASK, quest.id(), "");
            helper.assertTrue(fixture.now(quest).done(0), "enough food is handed over");
            helper.assertTrue(fixture.player().getInventory().countItem(food) == 2, "exactly what was asked is taken: "
                    + fixture.player().getInventory().countItem(food));
            helper.assertTrue(villages(helper).find(village.id()).orElseThrow().stockpile().amount(resource) == stored + FamineErrand.COUNT,
                    "and goes into the village's store");

            helper.assertTrue(fixture.settle(quest, "gift"), "given away, it is settled");
            helper.assertTrue(fixture.now(quest).state() == Quest.State.DONE, "done");
            helper.assertTrue(fixture.relation(quest.giver()) - before == 15, "the giver is grateful: " + fixture.relation(quest.giver()));
            helper.assertTrue(fixture.chronicled("quest_famine"), "the village writes it in its chronicle");
        } finally {
            fixture.close();
        }
        helper.succeed();
    }

    /**
     * A village whose watch saw many foes asks for a hunt; each monster the player kills near it
     * counts (a cow does not, nor a monster far off), the journal says how many, the map sends the
     * player round the village and then back to the giver; the treasury pays.
     */
    static void aHuntCountsTheMonstersThePlayerKillsNearTheVillage(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Vila da Caça");
        try {
            var village = fixture.village();
            ChronicleSavedData.of(fixture.level()).note(village.id(), village.day(), day -> day.sighted("minecraft:zombie", 9, true));
            var offers = fixture.quests().offers(fixture.level(), village, HuntErrand.ID);
            helper.assertTrue(offers.size() == 1, "a village that saw many foes asks for a hunt: " + offers);
            var quest = fixture.taken(offers.getFirst());
            var marks = new QuestMarks(fixture.quests());
            var going = marks.taken(fixture.player(), fixture.level()).stream().filter(pin -> pin.id() == quest.id()).findFirst()
                    .orElseThrow().targets().getFirst();
            helper.assertTrue(going.isPlace() && going.place().equals("home") && going.at().x() == fixture.center().x(),
                    "the map sends the player round the village: " + going);

            var player = fixture.player();
            var level = fixture.level();
            var cow = helper.spawn(EntityType.COW, AT.east(2));
            cow.hurtServer(level, level.damageSources().playerAttack(player), 1000);
            helper.assertTrue(fixture.now(quest).tally(0) == 0, "a cow is no monster");
            for (int i = 0; i < HuntErrand.COUNT; i++) {
                var zombie = helper.spawn(EntityType.ZOMBIE, AT.east(2));
                zombie.hurtServer(level, level.damageSources().playerAttack(player), 1000);
            }
            var hunted = fixture.now(quest);
            helper.assertTrue(hunted.tally(0) == HuntErrand.COUNT && hunted.done(0), "each monster killed counts: " + hunted.tally());
            var view = fixture.quests().journal(player, level).quests().stream().filter(each -> each.id() == quest.id()).findFirst()
                    .orElseThrow();
            helper.assertTrue(view.steps().getFirst().hint().args().getLast().amount() == HuntErrand.COUNT,
                    "the journal says how many: " + view.steps().getFirst().hint());
            var back = marks.taken(player, level).stream().filter(pin -> pin.id() == quest.id()).findFirst().orElseThrow()
                    .targets().getFirst();
            helper.assertTrue(back.settle() && !back.isPlace(), "then back to the giver: " + back);

            int emeralds = player.getInventory().countItem(Items.EMERALD);
            helper.assertTrue(fixture.settle(quest, "reward"), "the hunt is settled");
            helper.assertTrue(player.getInventory().countItem(Items.EMERALD) - emeralds == HuntErrand.PAY, "the treasury pays");
            helper.assertTrue(fixture.chronicled("quest_hunt"), "the village writes it in its chronicle");
        } finally {
            fixture.close();
        }
        helper.succeed();
    }

    /**
     * Someone has a letter for the nearest neighbour: taking the errand hands it over; getting to the
     * neighbour's center without it does nothing, with it the letter is delivered and taken away.
     */
    static void aLetterIsCarriedIntoTheNeighbourVillage(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Vila da Carta");
        var level = fixture.level();
        var neighbour = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(AT.east(6))), Landscape.PLAINS), "Vila Vizinha",
                level.getSeed(), level.getGameTime());
        villages(helper).save(neighbour);
        try {
            var offers = fixture.quests().offers(level, fixture.village(), LetterErrand.ID);
            helper.assertTrue(offers.size() == 1 && offers.getFirst().places().get(LetterErrand.NEIGHBOUR).name().equals("Vila Vizinha"),
                    "a letter for the nearest neighbour: " + offers);
            var quest = fixture.taken(offers.getFirst());
            var player = fixture.player();
            helper.assertTrue(QuestLetters.carried(player).contains(quest.id()), "the letter is handed over with the errand");
            var there = center(neighbour);

            QuestLetters.take(player, quest.id());
            fixture.standAt(there);
            fixture.look();
            helper.assertTrue(!fixture.now(quest).done(0), "without the letter, nothing is delivered");

            player.getInventory().add(QuestLetters.of(quest, "Ana", "Vila Vizinha"));
            fixture.look();
            helper.assertTrue(fixture.now(quest).done(0), "with it, it is delivered");
            helper.assertTrue(QuestLetters.carried(player).isEmpty(), "and handed over");
        } finally {
            fixture.close();
            villages(helper).remove(neighbour.id());
        }
        helper.succeed();
    }

    /**
     * A bounty on a hideout points the map at its site; the step waits while the hideout stands and is
     * done once it is found cleared; settled, the treasury pays and the bounty's loot is handed over.
     * A bounty whose site turns out to bear no hut fails at the next look.
     */
    static void aBountyIsDoneWhenItsHideoutIsClearedAndFailsWhereNoneCanStand(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Vila do Covil");
        var level = fixture.level();
        var data = Bandits.data(level);
        var center = fixture.center();
        var site = new Position(center.x() + 300, center.y(), center.z() + 300);
        var unfit = new Position(center.x() - 900, center.y(), center.z() - 900);
        try {
            var quest = fixture.take(new ErrandSource(new HideoutErrand()), List.of(new Lead.Hideout(site, 424)));
            long key = key(site);
            var pos = new BlockPos(site.x(), site.y(), site.z());
            data.put(new BanditSavedData.Hut(key, pos, "plains", BanditSavedData.HutState.STANDING, level.getGameTime()));
            var target = new QuestMarks(fixture.quests()).taken(fixture.player(), level).stream().filter(pin -> pin.id() == quest.id())
                    .findFirst().orElseThrow().targets().getFirst();
            helper.assertTrue(target.isPlace() && target.at().equals(new KingdomMap.Point(site.x(), site.z())),
                    "the map points at the hideout: " + target);

            fixture.look();
            helper.assertTrue(!fixture.now(quest).done(0), "while the hideout stands, the bounty waits");
            data.put(data.hut(key).orElseThrow().with(BanditSavedData.HutState.CLEARED));
            fixture.look();
            helper.assertTrue(fixture.now(quest).done(0), "found cleared, the bounty is earned");

            int emeralds = fixture.player().getInventory().countItem(Items.EMERALD);
            int filled = filled(fixture.player());
            helper.assertTrue(fixture.settle(quest, "bounty"), "the bounty is settled");
            helper.assertTrue(fixture.player().getInventory().countItem(Items.EMERALD) - emeralds >= HideoutErrand.BOUNTY,
                    "the treasury pays the bounty");
            helper.assertTrue(filled(fixture.player()) > filled + 1, "and a share of the loot comes with it");
            helper.assertTrue(fixture.chronicled("quest_hideout"), "the village writes it in its chronicle");

            var doomed = fixture.take(new ErrandSource(new HideoutErrand()), List.of(new Lead.Hideout(unfit, 1270)));
            data.put(new BanditSavedData.Hut(key(unfit), new BlockPos(unfit.x(), unfit.y(), unfit.z()), "plains",
                    BanditSavedData.HutState.UNSUITABLE, level.getGameTime()));
            fixture.quests().lapse(level);
            helper.assertTrue(fixture.now(doomed).state() == Quest.State.FAILED, "a site no hut can stand on fails the bounty");
        } finally {
            fixture.close();
        }
        helper.succeed();
    }

    /**
     * A traveller's tale sends the player to a spot in the wilds; looked at from another dimension the
     * mission is not taken for lost; reached, it is shared with the village: a book for the player, coin
     * for the store. And a raid on the village is a lead for the raid errand where bandits roam.
     */
    static void aTaleIsFollowedToItsSpotAndSharedWithTheVillage(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Vila da Taberna");
        var level = fixture.level();
        try {
            var quest = fixture.take(new ErrandSource(new TaleErrand()), List.of(new Lead.Tavern(fixture.center())));
            var spot = quest.places().get(TaleErrand.CACHE).at();
            var nether = level.getServer().getLevel(Level.NETHER);
            if (nether != null) {
                fixture.quests().lapse(nether);
                helper.assertTrue(fixture.now(quest).active(), "looked at from the Nether, the mission still stands");
            }
            fixture.standAt(new Position(spot.x() + TaleErrand.RADIUS + 2, spot.y(), spot.z()));
            fixture.look();
            helper.assertTrue(!fixture.now(quest).done(0), "not there yet");
            fixture.standAt(spot);
            fixture.look();
            helper.assertTrue(fixture.now(quest).done(0), "at the spot, the tale is found true");
            fixture.standAt(center(fixture.village()));

            long coin = fixture.village().stockpile().amount(EMERALD);
            helper.assertTrue(fixture.settle(quest, "share"), "the find is shared");
            helper.assertTrue(villages(helper).find(fixture.village().id()).orElseThrow().stockpile().amount(EMERALD)
                    == coin + TaleErrand.SHARED, "the village's share goes to its store");
            helper.assertTrue(fixture.player().getInventory().countItem(BuiltInRegistries.ITEM.getValue(
                    Identifier.parse("citymustgrow:skill_book"))) == 1, "the player keeps the book");

            var mod = CityMustGrow.running().orElseThrow();
            Bandits.data(level).raided(fixture.village().id().value().toString(), level.getServer().overworld().getDayTime() / 24_000L);
            var raided = QuestLeads.of(level, fixture.village()).stream().anyMatch(Lead.Raided.class::isInstance);
            helper.assertTrue(raided == mod.bandits().on(level), "a raid is a lead where bandits roam: " + raided);
        } finally {
            fixture.close();
        }
        helper.succeed();
    }

    private static long key(Position site) {
        return HutSites.key(Math.floorDiv(site.x(), HutSites.REGION), Math.floorDiv(site.z(), HutSites.REGION));
    }

    private static int filled(ServerPlayer player) {
        int filled = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            filled += player.getInventory().getItem(slot).isEmpty() ? 0 : 1;
        }
        return filled;
    }

    private static ServerPlayer connect(GameTestHelper helper, String name) {
        var server = helper.getLevel().getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "errand-" + Math.abs(name.hashCode() % 1000)),
                false);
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
