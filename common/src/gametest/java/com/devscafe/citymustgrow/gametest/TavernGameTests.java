package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.common.tavern.Purse;
import com.devscafe.citymustgrow.common.tavern.RetinueBodies;
import com.devscafe.citymustgrow.common.tavern.TavernPlaces;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.VillageGrowth;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import com.devscafe.citymustgrow.core.structure.Brief;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.tavern.Hiring;
import com.devscafe.citymustgrow.core.tavern.Presence;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.TavernAct;
import com.devscafe.citymustgrow.protocol.TavernView;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;

/**
 * Taverns in the world (decision tavernas-e-mercenarios): a town that wants one raises the
 * generator's tavern with its bar and its keeper, whom a player uses to open it; a band hired there
 * follows its player; wages unpaid send followers away; a companion joins one player, once, in the
 * whole world.
 */
final class TavernGameTests {

    private static final ResourceId TAVERN = TavernPlaces.TAVERN;
    private static final int PEOPLE = 16;

    private TavernGameTests() {
    }

    /** A town of {@link #PEOPLE}, fed and roomy, saved with the level, whose tavern lot has its north-west corner at {@code origin}. */
    record Town(Village village, Lot lot, StructureRecipe recipe) {
    }

    static Town town(GameTestHelper helper, String name, BlockPos origin) {
        return town(helper, name, origin, VillageLevel.TOWN);
    }

    private static Town town(GameTestHelper helper, String name, BlockPos origin, int villageLevel) {
        return town(helper, name, origin, villageLevel, new VillageId(UUID.randomUUID()));
    }

    /**
     * A standing town tavern whose taproom today holds what {@code wanted} asks («taberna viva»: who
     * is in goes by the day, and a tavern's own draw by its village): the first of a fixed row of
     * villages whose day it is.
     */
    static Town lively(GameTestHelper helper, String name, BlockPos origin, java.util.function.Predicate<Presence.Today> wanted) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        for (int attempt = 0; attempt < 96; attempt++) {
            var town = town(helper, name, origin, VillageLevel.TOWN, new VillageId(new UUID(name.hashCode(), attempt)));
            stands(helper, town);
            var tavern = TavernPlaces.of(level, town.village().id()).orElseThrow();
            if (wanted.test(mod.taverns().today(level, tavern))) {
                return town;
            }
            forget(helper, town);
        }
        throw helper.assertionException(net.minecraft.network.chat.Component.literal("no village of " + name + " has its day today"));
    }

    private static Town town(GameTestHelper helper, String name, BlockPos origin, int villageLevel, VillageId id) {
        var level = helper.getLevel();
        var village = Village.found(id, VillageSite.at(SettlementScanner.position(origin),
                Landscape.PLAINS), name, level.getSeed(), level.getGameTime());
        for (int i = 0; i < PEOPLE; i++) {
            village.census().arrive(village.day());
        }
        village.raiseLevel(villageLevel);
        village.updateHomes(40);
        village.stockpile().deposit(ResourceId.parse("bread"), 2_000);
        var shipped = CityMustGrow.running().orElseThrow().content().buildings().stream()
                .filter(type -> type.id().equals(TAVERN)).findFirst().orElseThrow().generated().orElseThrow();
        var recipe = Structures.design(new Brief(shipped.type(), shipped.floors(), shipped.beds(), shipped.minWidth(), shipped.maxWidth(),
                        shipped.minDepth(), shipped.maxDepth(), Palettes.DEFAULT, Long.MAX_VALUE, name.hashCode()))
                .orElseThrow(() -> helper.assertionException(net.minecraft.network.chat.Component.literal("no tavern was designed")));
        var lot = new Lot(TAVERN, SettlementScanner.position(origin), recipe.width(), recipe.depth());
        return new Town(village, lot, recipe);
    }

    /** The town's tavern stands: its lot is in its plan, built from its recipe. */
    static void stands(GameTestHelper helper, Town town) {
        town.village().plan().add(town.lot());
        villages(helper).save(town.village());
        helper.getLevel().getDataStorage().computeIfAbsent(WorksSavedData.TYPE).finished(town.village().id(), town.lot(),
                town.recipe().id(), 0);
    }

    static void forget(GameTestHelper helper, Town town) {
        var level = helper.getLevel();
        level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE).forget(town.village().id(), town.lot());
        villages(helper).remove(town.village().id());
        keepers(level, town).forEach(Actor::discard);
        CityMustGrow.running().orElseThrow().taverns().folk().clear(town.village().id());
    }

    /** The lowest corner of the test's box, so a structure laid from it stays inside however the test is turned. */
    static BlockPos corner(GameTestHelper helper, int inset) {
        var a = helper.absolutePos(new BlockPos(inset, 0, inset));
        var b = helper.absolutePos(new BlockPos(23 - inset, 0, 23 - inset));
        return new BlockPos(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()));
    }

    static List<Actor> keepers(ServerLevel level, Town town) {
        return level.getEntitiesOfClass(Actor.class, new AABB(town.lot().origin().x() - 16, town.lot().origin().y() - 4,
                        town.lot().origin().z() - 16, town.lot().maxX() + 16, town.lot().origin().y() + 16, town.lot().maxZ() + 16),
                actor -> actor.persona().filter(Taverns.KEEPER::equals).isPresent()
                        && actor.village().filter(town.village().id()::equals).isPresent());
    }

    static ServerPlayer player(GameTestHelper helper, String name, BlockPos at, int emeralds) {
        var player = GameTestSupport.connectPlayer(helper, name);
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        if (emeralds > 0) {
            player.getInventory().add(new ItemStack(Items.EMERALD, Math.min(64, emeralds)));
            if (emeralds > 64) {
                player.getInventory().add(new ItemStack(Items.EMERALD, emeralds - 64));
            }
        }
        return player;
    }

    static void leave(GameTestHelper helper, ServerPlayer... players) {
        var mod = CityMustGrow.running().orElseThrow();
        for (var player : players) {
            Taverns.data(helper.getLevel()).put(player.getUUID(), Retinue.NONE);
            mod.taverns().bodies().of(player.getUUID()).forEach(Actor::discard);
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    static BlockPos keeperSpot(GameTestHelper helper, Town town) {
        return TavernPlaces.of(helper.getLevel(), town.village().id()).orElseThrow().keeper();
    }

    /**
     * A town of sixteen people, fed, wants a tavern and a village of as many does not; the
     * generator's tavern goes up whole with its bar (barrels behind a counter) and its tables; a
     * keeper takes his place behind the bar, and a player's use of him opens the tavern, with this
     * week's bands for hire.
     */
    static void aTownThatWantsATavernRaisesOneAndItsKeeperOpensIt(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        var content = mod.content();
        var origin = corner(helper, 2);
        var town = town(helper, "Taberneira", origin);
        helper.assertTrue(town.village().population() >= 14, "the fixture's town has its people: " + town.village().population());
        helper.assertTrue(VillageGrowth.needs(town.village(), content.progression(), content.economy().diet()).stream()
                .map(BuildingType::id).anyMatch(TAVERN::equals), "a town of sixteen fed people wants a tavern");
        var hamlet = town(helper, "Aldeola", origin, VillageLevel.VILLAGE);
        helper.assertFalse(VillageGrowth.needs(hamlet.village(), content.progression(), content.economy().diet()).stream()
                .map(BuildingType::id).anyMatch(TAVERN::equals), "a village of as many waits for its town");

        var dimension = mod.runtime().flatMap(runtime -> runtime.dimension(level.dimension())).orElseThrow();
        var raised = dimension.raise(town.recipe().id(), origin);
        helper.assertTrue(raised.isPresent() && raised.getAsInt() > 200, "the tavern goes up: " + raised);
        stands(helper, town);
        var lot = town.lot();
        int kegs = 0;
        int barrels = 0;
        int counters = 0;
        int chairs = 0;
        for (var pos : BlockPos.betweenClosed(origin.offset(0, 1, 0), origin.offset(lot.width() - 1, 1, lot.depth() - 1))) {
            var state = level.getBlockState(pos);
            // A keg is a log stood on end behind the bar, one block high: a post of the wall goes on up.
            kegs += state.is(Blocks.SPRUCE_LOG) && level.getBlockState(pos.above()).isAir() ? 1 : 0;
            barrels += state.is(Blocks.BARREL) ? 1 : 0;
            counters += state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.TOP ? 1 : 0;
            chairs += state.getBlock() instanceof StairBlock ? 1 : 0;
        }
        helper.assertTrue(kegs >= 2 && counters >= 3 && chairs >= 2,
                "the taproom has its bar and a table: " + kegs + " kegs, " + counters + " slabs, " + chairs + " stairs");
        // A barrel is a fisherman's job site: one behind the bar would make a fisherman of whoever passed.
        helper.assertTrue(barrels == 0, "no barrel stands in the taproom: " + barrels);

        mod.taverns().keep(level);
        var spot = keeperSpot(helper, town);
        var keepers = keepers(level, town);
        helper.assertTrue(keepers.size() == 1 && keepers.getFirst().blockPosition().closerThan(spot, 1.5),
                "a keeper behind the bar at " + spot + ": " + keepers.stream().map(Actor::blockPosition).toList());
        mod.taverns().keep(level);
        helper.assertTrue(keepers(level, town).size() == 1, "and only one");

        var player = player(helper, "tavern-goer", spot, 0);
        var used = mod.onEntityUse(player, InteractionHand.MAIN_HAND, keepers.getFirst());
        helper.assertTrue(used == InteractionResult.SUCCESS, "using the keeper is the tavern's: " + used);
        // «Taberna viva»: the keeper is a plain seller of the tavern's goods, no more the hiring board.
        helper.assertTrue(player.containerMenu instanceof com.devscafe.citymustgrow.protocol.TradeMenu trade
                        && trade.getOffers().size() >= 5
                        && trade.getOffers().stream().anyMatch(offer -> offer.getResult().is(Items.HONEY_BOTTLE)),
                "the keeper sells drink and food: " + player.containerMenu);
        player.closeContainer();
        helper.assertTrue(mod.onEntityUse(player, InteractionHand.OFF_HAND, keepers.getFirst()) == InteractionResult.SUCCESS
                        && !(player.containerMenu instanceof com.devscafe.citymustgrow.protocol.TradeMenu),
                "the off hand opens nothing more");
        var view = mod.taverns().view(player, town.village().id()).orElseThrow();
        helper.assertTrue(view.bands().size() == 3 && view.village().equals("Taberneira") && view.cap() == 4,
                "this week's three bands, for a player of four men: " + view.bands());
        var today = mod.taverns().today(level, TavernPlaces.of(level, town.village().id()).orElseThrow());
        helper.assertTrue(view.bands().stream().noneMatch(band -> band.verdict() == TavernView.Verdict.OK)
                        && view.bands().stream().allMatch(band -> today.bands().contains(band.index())
                        ? band.verdict() == TavernView.Verdict.PURSE || band.verdict() == TavernView.Verdict.FULL
                        : band.verdict() == TavernView.Verdict.GONE),
                "a player with no emeralds can hire none, and a band not in today none at all: "
                        + view.bands().stream().map(TavernView.Band::verdict).toList() + " " + today);

        leave(helper, player);
        forget(helper, town);
        for (var pos : BlockPos.betweenClosed(origin.offset(0, 0, 0), origin.offset(lot.width() - 1, 11, lot.depth() - 1))) {
            level.setBlock(pos, pos.getY() == origin.getY() ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeed();
    }

    /** A band hired at the bar is paid for, gone from the tavern for everyone, and follows its player about. */
    static void aMercenaryBandIsHiredAndFollowsItsPlayer(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        var town = lively(helper, "Mercenaria", corner(helper, 2), today -> !today.bands().isEmpty());
        var spot = keeperSpot(helper, town);
        var player = player(helper, "band-hirer", spot, 128);
        // Leadership enough to lead the biggest band a town's tavern has.
        var led = new EnumMap<Skill, Long>(Skill.class);
        led.put(Skill.LEADERSHIP, XpCurve.threshold(8) * 100);
        Sheets.data(level).put(player.getUUID(), new Sheet(led, List.of(), Map.of()));
        var view = mod.taverns().view(player, town.village().id()).orElseThrow();
        helper.assertTrue(view.cap() == 8, "eight levels of Leadership lead eight: " + view.cap());
        var band = view.bands().stream().filter(shown -> shown.verdict() == TavernView.Verdict.OK).findFirst()
                .orElseThrow(() -> helper.assertionException(net.minecraft.network.chat.Component.literal("no band to hire: " + view.bands())));
        int before = Purse.count(player);
        helper.assertTrue(mod.taverns().act(player, TavernAct.hire(view.tavern(), band.index())) == Hiring.Verdict.OK, "the band is hired");
        var retinue = Taverns.data(level).retinue(player.getUUID());
        helper.assertTrue(retinue.size() == band.count() && Purse.count(player) == before - band.price(),
                "the band joins and is paid for: " + retinue.size() + " of " + band.count() + ", " + Purse.count(player) + " emeralds left");
        helper.assertTrue(mod.taverns().act(player, TavernAct.hire(view.tavern(), band.index())) == Hiring.Verdict.GONE,
                "a band hired is gone from the tavern");
        var stranger = player(helper, "band-latecomer", spot, 128);
        helper.assertTrue(mod.taverns().view(stranger, town.village().id()).orElseThrow().bands().get(band.index()).verdict()
                == TavernView.Verdict.GONE, "for everyone");
        leave(helper, stranger);
        var bodies = mod.taverns().bodies().of(player.getUUID());
        helper.assertTrue(bodies.size() == band.count() && bodies.stream().allMatch(RetinueBodies::follower)
                        && bodies.stream().allMatch(body -> body.distanceTo(player) < 6 && body.combatant() && body.village().isEmpty()),
                "each of them has a body beside the player, fighting for no village: " + bodies.size());
        // The player walks off: they follow.
        var away = helper.absolutePos(new BlockPos(12, 1, 12));
        player.snapTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
        helper.succeedWhen(() -> {
            var following = mod.taverns().bodies().of(player.getUUID());
            helper.assertTrue(following.size() == band.count() && following.stream().allMatch(body -> body.distanceTo(player) < 7),
                    "they walk after the player: " + following.stream().map(body -> (int) body.distanceTo(player)).toList());
            leave(helper, player);
            forget(helper, town);
        });
    }

    /** Pay day: the purse pays whom it can, in the order they joined; the unpaid leave, body and all. */
    static void unpaidFollowersLeaveAndPaidOnesStay(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        long today = Taverns.today(level);
        var troop = ResourceId.parse("citymustgrow:troop/plains/footman");
        var player = player(helper, "wage-payer", helper.absolutePos(new BlockPos(5, 1, 5)), 4);
        var data = Taverns.data(level);
        data.put(player.getUUID(), Retinue.NONE.hire(troop, 3, 2, today - 1));
        mod.taverns().follow(player);
        helper.assertTrue(mod.taverns().bodies().of(player.getUUID()).size() == 3, "three bodies follow");
        mod.taverns().payday(player);
        var kept = data.retinue(player.getUUID());
        helper.assertTrue(kept.size() == 2 && Purse.count(player) == 0 && kept.paidUntil() == today,
                "four emeralds pay two of three a day's wage: " + kept.size() + " stay, " + Purse.count(player) + " left");
        helper.assertTrue(mod.taverns().bodies().of(player.getUUID()).size() == 2, "the unpaid one's body goes");
        mod.taverns().payday(player);
        helper.assertTrue(data.retinue(player.getUUID()).size() == 2, "paid for today, nothing more is asked today");
        // A day later, nothing in the purse: they all leave.
        data.put(player.getUUID(), new Retinue(kept.members(), today - 1, kept.nextNumber()));
        mod.taverns().payday(player);
        helper.assertTrue(data.retinue(player.getUUID()).members().isEmpty() && mod.taverns().bodies().of(player.getUUID()).isEmpty(),
                "with an empty purse everyone leaves");
        leave(helper, player);
        helper.succeed();
    }

    /** A companion sitting in a tavern joins the first player who meets their terms, and no one else, ever, while they follow them. */
    static void aCompanionJoinsOnePlayerOnlyOncePerWorld(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        var town = lively(helper, "Companheira", corner(helper, 2), today -> !today.companions().isEmpty());
        var spot = keeperSpot(helper, town);
        var seated = mod.taverns().seated(level).getOrDefault(town.village().id(), List.of());
        helper.assertTrue(!seated.isEmpty(), "companions sit in the tavern this week: " + mod.taverns().seated(level));
        var downstairs = mod.taverns().today(level, TavernPlaces.of(level, town.village().id()).orElseThrow()).companions();
        var companion = seated.stream().filter(sitting -> downstairs.contains(sitting.id())).findFirst().orElseThrow();
        var keeperAt = keeperSpot(helper, town);
        helper.assertTrue(mod.taverns().parties(level).stream().anyMatch(party -> party.kind().equals(Taverns.TAVERN_PARTY)
                        && party.x() == keeperAt.getX() && party.z() == keeperAt.getZ() && party.name().contains(companion.name())
                        && party.detail().equals("Companheira")),
                "the map shows the tavern with its companions: " + mod.taverns().parties(level));
        var ana = player(helper, "companion-ana", spot, 128);
        var rui = player(helper, "companion-rui", spot, 128);
        for (var player : List.of(ana, rui)) {
            var xp = new EnumMap<Skill, Long>(Skill.class);
            xp.put(Skill.COMBAT, XpCurve.threshold(12) * 100);
            Sheets.data(level).put(player.getUUID(), new Sheet(xp, List.of(), Map.of()));
        }
        var tavern = town.village().id().value().toString();
        helper.assertTrue(mod.taverns().act(ana, TavernAct.recruit(tavern, companion.id())) == Hiring.Verdict.OK,
                companion.id() + " joins the first to ask");
        helper.assertTrue(Taverns.data(level).owner(companion.id()).filter(ana.getUUID()::equals).isPresent()
                && Purse.count(ana) == 128 - companion.price(), "they follow Ana, who paid " + companion.price());
        helper.assertTrue(mod.taverns().act(ana, TavernAct.recruit(tavern, companion.id())) == Hiring.Verdict.WITH_YOU,
                "not twice");
        helper.assertTrue(mod.taverns().act(rui, TavernAct.recruit(tavern, companion.id())) == Hiring.Verdict.TAKEN,
                "and not by another player");
        helper.assertTrue(mod.taverns().seated(level).values().stream().noneMatch(sitting -> sitting.contains(companion)),
                "they sit in no tavern any more");
        helper.assertTrue(Taverns.data(level).taken().equals(java.util.Set.of(companion.id())), "one companion taken in the world");
        mod.taverns().follow(ana);
        helper.assertTrue(mod.taverns().parties(level).stream().anyMatch(party -> party.kind().equals(Taverns.RETINUE_PARTY)
                        && party.name().equals("companion-ana") && party.detail().equals("1")),
                "and Ana's retinue: " + mod.taverns().parties(level));
        var body = mod.taverns().bodies().body(ana.getUUID(), companion.id());
        helper.assertTrue(body.isPresent() && body.get().getUUID().equals(Taverns.companionBody(companion.id()))
                        && body.get().getCustomName() != null && body.get().getCustomName().getString().equals(companion.name()),
                "their own body follows Ana, by name");
        leave(helper, ana, rui);
        helper.assertTrue(Taverns.data(level).owner(companion.id()).isEmpty(), "free again once Ana's retinue is gone");
        forget(helper, town);
        helper.succeed();
    }
}
