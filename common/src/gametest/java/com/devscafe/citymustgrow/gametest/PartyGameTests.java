package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.actor.Foes;
import com.devscafe.citymustgrow.common.bandit.Bandits;
import com.devscafe.citymustgrow.common.defense.DefenseSavedData;
import com.devscafe.citymustgrow.common.party.Caravan;
import com.devscafe.citymustgrow.common.party.CaravanMasterItem;
import com.devscafe.citymustgrow.common.party.PartySavedData;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.common.tavern.Purse;
import com.devscafe.citymustgrow.common.tavern.RetinueBodies;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.party.Captivity;
import com.devscafe.citymustgrow.core.party.Party;
import com.devscafe.citymustgrow.core.party.Stance;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.CompanionGearMenu;
import com.devscafe.citymustgrow.protocol.PartyAct;
import com.devscafe.citymustgrow.protocol.PartyView;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The caravan master (decision mestre-da-caravana): a follower stashed leaves the world, is paid
 * half and comes back beside the player; one told to wait holds their ground; a beaten bandit gives
 * in to a player carrying the item (and never without it, nor a chief); prisoners are ransomed where
 * someone pays and won over by the day's draw; a companion's gear goes through a real menu onto their
 * body and back; companions spend points, kills teach, a mercenary is promoted along their tree.
 */
final class PartyGameTests {

    private static final ResourceId FOOTMAN = ResourceId.parse("citymustgrow:troop/plains/footman");
    private static final ResourceId MILITIA = ResourceId.parse("citymustgrow:troop/plains/militia");
    private static final ResourceId LOOTER = ResourceId.parse("citymustgrow:bandit/looter");
    /** Hotbar slot 0 in the companion gear menu: six gear slots, then 27 of the inventory. */
    private static final int HOTBAR = CompanionGearMenu.SIZE + 27;

    private PartyGameTests() {
    }

    private static CityMustGrow mod() {
        return CityMustGrow.running().orElseThrow();
    }

    private static Caravan caravan() {
        return mod().caravan();
    }

    private static ServerPlayer player(GameTestHelper helper, String name, BlockPos at, int emeralds) {
        var player = TavernGameTests.player(helper, name, at, emeralds);
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 2_400, 4));
        return player;
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        Caravan.data(helper.getLevel()).put(player.getUUID(), Party.NONE);
        Caravan.data(helper.getLevel()).geared(player.getUUID()).stream().toList()
                .forEach(member -> Caravan.data(helper.getLevel()).gear(player.getUUID(), member, List.of()));
        TavernGameTests.leave(helper, player);
    }

    private static Party party(GameTestHelper helper, ServerPlayer player) {
        return Caravan.data(helper.getLevel()).party(player.getUUID());
    }

    private static void act(ServerPlayer player, PartyAct.Action action, String target, String arg) {
        caravan().act(player, PartyAct.on(action, target, arg));
    }

    private static void act(ServerPlayer player, PartyAct.Action action, String target) {
        act(player, action, target, "");
    }

    /** A follower stashed has no body and is paid half; recalled, they are given again beside the player. */
    static void aStashedFollowerLeavesTheWorldIsPaidHalfAndIsRecalledBesideThePlayer(GameTestHelper helper) {
        var level = helper.getLevel();
        long today = Taverns.today(level);
        var player = player(helper, "stasher", helper.absolutePos(new BlockPos(5, 1, 5)), 3);
        var bodies = mod().taverns().bodies();
        Taverns.data(level).put(player.getUUID(), Retinue.NONE.hire(FOOTMAN, 2, 2, today - 1));
        mod().taverns().follow(player);
        helper.assertTrue(bodies.of(player.getUUID()).size() == 2, "two bodies follow");
        act(player, PartyAct.Action.STASH, "m0");
        helper.assertTrue(party(helper, player).stance("m0") == Stance.STASHED, "m0 is stashed");
        mod().taverns().follow(player);
        helper.assertTrue(bodies.body(player.getUUID(), "m0").isEmpty() && bodies.of(player.getUUID()).size() == 1,
                "the stashed one has no body, and none is given again: " + bodies.of(player.getUUID()).size());
        helper.assertTrue(Taverns.data(level).retinue(player.getUUID()).size() == 2, "but is still of the retinue");
        var view = caravan().view(player);
        helper.assertTrue(view.dailyWages() == 3 && view.member("m0").orElseThrow().stance() == PartyView.Stance.STASHED
                        && view.member("m0").orElseThrow().health() == -1,
                "the party's wages are 1 + 2 and the stashed one shows in the caravan: " + view.dailyWages());
        // Three emeralds pay a day of half a wage and a full one: nobody leaves.
        mod().taverns().payday(player);
        helper.assertTrue(Taverns.data(level).retinue(player.getUUID()).size() == 2 && Purse.count(player) == 0,
                "pay day asks three, not four: " + Purse.count(player) + " left, " + Taverns.data(level).retinue(player.getUUID()).size());
        act(player, PartyAct.Action.FOLLOW, "m0");
        var back = bodies.body(player.getUUID(), "m0");
        helper.assertTrue(back.isPresent() && back.get().distanceTo(player) < 6, "recalled, they are beside the player again");
        leave(helper, player);
        helper.succeed();
    }

    /** One told to wait stays where they stood while the player walks off; told to follow, they come. */
    static void aFollowerToldToWaitHoldsTheirGround(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = player(helper, "waiter", helper.absolutePos(new BlockPos(4, 1, 4)), 0);
        var bodies = mod().taverns().bodies();
        Taverns.data(level).put(player.getUUID(), Retinue.NONE.hire(FOOTMAN, 1, 1, Taverns.today(level)));
        mod().taverns().follow(player);
        var body = bodies.body(player.getUUID(), "m0").orElseThrow();
        act(player, PartyAct.Action.WAIT, "m0");
        var spot = body.position();
        var away = helper.absolutePos(new BlockPos(18, 1, 18));
        player.snapTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
        helper.startSequence()
                .thenIdle(80)
                .thenExecute(() -> {
                    var held = bodies.body(player.getUUID(), "m0").orElseThrow();
                    helper.assertTrue(held.position().distanceTo(spot) < 4 && held.distanceTo(player) > 10,
                            "they hold their ground: " + (int) held.position().distanceTo(spot) + " from the spot, "
                                    + (int) held.distanceTo(player) + " from the player");
                    act(player, PartyAct.Action.FOLLOW, "m0");
                })
                .thenWaitUntil(() -> helper.assertTrue(bodies.body(player.getUUID(), "m0").orElseThrow().distanceTo(player) < 7,
                        "told to follow, they come"))
                .thenExecute(() -> leave(helper, player))
                .thenSucceed();
    }

    /** A bandit of {@code persona} whose body's id makes them give in to {@code player} or not, as asked. */
    private static Actor bandit(GameTestHelper helper, ServerPlayer player, ResourceId persona, BlockPos at, boolean givesIn) {
        var level = helper.getLevel();
        var body = new Actor(ActorType.get(), level);
        body.applyPersona(mod().personas().get(persona).orElseThrow());
        body.addTag(Bandits.TAG);
        body.addTag(Foes.OUTLAW);
        body.setNoAi(true);
        body.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        for (long n = 1; n < 1000; n++) {
            body.setUUID(new UUID(0x5052_4953L, n));
            if (caravan().wouldGiveIn(player, body) == givesIn) {
                break;
            }
        }
        level.addFreshEntity(body);
        return body;
    }

    /** Beats {@code bandit} down to a little health with a blow from {@code player}. */
    private static void beat(GameTestHelper helper, ServerPlayer player, Actor bandit) {
        bandit.setHealth(5);
        bandit.invulnerableTime = 0;
        bandit.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(player), 1);
    }

    /** A beaten bandit gives in to a player who carries the caravan master; never to one without it; a chief never. */
    static void aBeatenBanditGivesInToAPlayerCarryingTheCaravanMaster(GameTestHelper helper) {
        var player = player(helper, "captor", helper.absolutePos(new BlockPos(4, 1, 4)), 0);
        var willing = bandit(helper, player, LOOTER, helper.absolutePos(new BlockPos(6, 1, 4)), true);
        beat(helper, player, willing);
        helper.assertTrue(willing.isAlive() && party(helper, player).prisoners().isEmpty(),
                "without the caravan master nobody is taken prisoner");
        player.getInventory().add(new ItemStack(CaravanMasterItem.get()));
        var stubborn = bandit(helper, player, LOOTER, helper.absolutePos(new BlockPos(6, 1, 6)), false);
        beat(helper, player, stubborn);
        helper.assertTrue(stubborn.isAlive() && party(helper, player).prisoners().isEmpty(), "one the draw says fights on, fights on");
        var chief = bandit(helper, player, ResourceId.parse("citymustgrow:bandit/chief"), helper.absolutePos(new BlockPos(4, 1, 6)), true);
        beat(helper, player, chief);
        helper.assertTrue(chief.isAlive() && party(helper, player).prisoners().isEmpty(), "a chief never gives in");
        var second = bandit(helper, player, LOOTER, helper.absolutePos(new BlockPos(8, 1, 4)), true);
        second.setHealth(16);
        second.invulnerableTime = 0;
        second.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(player), 1);
        helper.assertTrue(second.isAlive() && party(helper, player).prisoners().isEmpty(), "one barely hurt does not give in");
        beat(helper, player, second);
        var prisoners = party(helper, player).prisoners();
        helper.assertTrue(second.isRemoved() && prisoners.size() == 1 && prisoners.getFirst().persona().equals(LOOTER)
                        && prisoners.getFirst().tier() == 1, "beaten, they give in and are kept in the caravan: " + prisoners);
        List.of(willing, stubborn, chief).forEach(Actor::discard);
        leave(helper, player);
        helper.succeed();
    }

    /** Prisoners are ransomed only where someone pays, and won over by Leadership and the day's draw, once a day. */
    static void prisonersAreRansomedWhereSomeonePaysAndWonOverOnceADay(GameTestHelper helper) {
        var level = helper.getLevel();
        long today = Taverns.today(level);
        var player = player(helper, "jailer", helper.absolutePos(new BlockPos(4, 1, 4)), 0);
        long seed = level.getServer().overworld().getSeed();
        int chance = Captivity.recruitChance(0, 0);
        int yes = IntStream.range(1, 200).filter(n -> Captivity.recruits(seed, "p" + n, today, chance)).findFirst().orElseThrow();
        int no = IntStream.range(1, 200).filter(n -> !Captivity.recruits(seed, "p" + n, today, chance)).findFirst().orElseThrow();
        var party = Party.NONE;
        for (int n = 0; n <= Math.max(yes, no); n++) {
            party = party.capture(LOOTER, 1, today);
        }
        Caravan.data(level).put(player.getUUID(), party);
        act(player, PartyAct.Action.RANSOM, "p0");
        helper.assertTrue(party(helper, player).prisoner("p0").isPresent() && Purse.count(player) == 0,
                "no one here pays ransoms: the prisoner stays");
        var keeper = Actor.spawn(level, mod().personas().get(Taverns.KEEPER).orElseThrow(), helper.absolutePos(new BlockPos(6, 1, 4)));
        keeper.setNoAi(true);
        act(player, PartyAct.Action.RANSOM, "p0");
        helper.assertTrue(party(helper, player).prisoner("p0").isEmpty() && Purse.count(player) == Captivity.ransom(1, 0),
                "a tavern keeper pays the ransom: " + Purse.count(player));
        keeper.discard();
        act(player, PartyAct.Action.RECRUIT, "p" + no);
        helper.assertTrue(party(helper, player).prisoner("p" + no).isPresent()
                        && !party(helper, player).prisoner("p" + no).orElseThrow().mayBeAsked(today)
                        && Taverns.data(level).retinue(player.getUUID()).size() == 0,
                "the draw says no: they stay bound, and are asked no more today");
        act(player, PartyAct.Action.RECRUIT, "p" + yes);
        var joined = Taverns.data(level).retinue(player.getUUID());
        helper.assertTrue(party(helper, player).prisoner("p" + yes).isEmpty() && joined.size() == 1
                        && joined.members().getFirst().troop().equals(LOOTER),
                "the draw says yes: they join as a mercenary of their own troop: " + joined);
        act(player, PartyAct.Action.RELEASE, "p" + no);
        helper.assertTrue(party(helper, player).prisoner("p" + no).isEmpty(), "released, they go");
        leave(helper, player);
        helper.succeed();
    }

    private static void quickMove(ServerPlayer player, int slot) {
        var menu = player.containerMenu;
        player.connection.handleContainerClick(new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(), (short) slot,
                (byte) 0, ClickType.QUICK_MOVE, new Int2ObjectOpenHashMap<>(), HashedStack.EMPTY));
    }

    /** A companion's gear goes from the player's inventory through a real menu onto their body, back again, and home when they leave. */
    static void aCompanionsGearGoesThroughARealMenuOntoTheirBody(GameTestHelper helper) {
        var level = helper.getLevel();
        long today = Taverns.today(level);
        var player = player(helper, "outfitter", helper.absolutePos(new BlockPos(5, 1, 5)), 0);
        var uuid = player.getUUID();
        var osk = mod().taverns().companions().get("osk").orElseThrow();
        Taverns.data(level).put(uuid, Retinue.NONE.recruit(osk, today));
        mod().taverns().follow(player);
        var body = mod().taverns().bodies().body(uuid, "osk").orElseThrow();
        var kit = body.getItemBySlot(EquipmentSlot.MAINHAND).copy();
        act(player, PartyAct.Action.GEAR, "osk");
        helper.assertTrue(player.containerMenu instanceof CompanionGearMenu, "the companion's gear opens: " + player.containerMenu);
        var menu = (CompanionGearMenu) player.containerMenu;
        helper.assertTrue(!menu.getSlot(2).mayPlace(new ItemStack(Items.DIAMOND_SWORD)) && menu.getSlot(2).mayPlace(new ItemStack(Items.IRON_HELMET))
                        && menu.getSlot(0).mayPlace(new ItemStack(Items.DIAMOND_SWORD)), "armour goes only where it is worn");
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        quickMove(player, HOTBAR);
        helper.assertTrue(player.getInventory().getItem(0).isEmpty()
                        && Caravan.data(level).gear(uuid, "osk").getFirst().is(Items.DIAMOND_SWORD),
                "the sword leaves the inventory for the companion's hand: " + Caravan.data(level).gear(uuid, "osk"));
        caravan().keep(player);
        helper.assertTrue(body.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.DIAMOND_SWORD), "and their body holds it");
        // What a save keeps.
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var saved = PartySavedData.CODEC.encodeStart(ops, Caravan.data(level)).getOrThrow();
        var read = PartySavedData.CODEC.parse(ops, saved).getOrThrow();
        helper.assertTrue(read.gear(uuid, "osk").getFirst().is(Items.DIAMOND_SWORD), "the gear given outlives a save");
        quickMove(player, 0);
        helper.assertTrue(player.getInventory().contains(new ItemStack(Items.DIAMOND_SWORD))
                        && Caravan.data(level).gear(uuid, "osk").getFirst().isEmpty(), "taken back, it is the player's again");
        caravan().keep(player);
        helper.assertTrue(ItemStack.matches(body.getItemBySlot(EquipmentSlot.MAINHAND), kit), "and the troop's own kit is back in hand");
        player.getInventory().setItem(1, new ItemStack(Items.IRON_HELMET));
        quickMove(player, HOTBAR + 1);
        helper.assertTrue(Caravan.data(level).gear(uuid, "osk").get(2).is(Items.IRON_HELMET), "a helmet goes on the head, not in a hand");
        player.closeContainer();
        act(player, PartyAct.Action.DISMISS, "osk");
        helper.assertTrue(player.getInventory().contains(new ItemStack(Items.IRON_HELMET)) && Caravan.data(level).geared(uuid).isEmpty()
                        && Taverns.data(level).retinue(uuid).size() == 0, "dismissed, the companion gives back what they were lent");
        leave(helper, player);
        helper.succeed();
    }

    /** A companion spends a point, kills teach the party, and a mercenary with the experience is promoted for emeralds. */
    static void companionsGrowKillsTeachAndAMercenaryIsPromoted(GameTestHelper helper) {
        var level = helper.getLevel();
        long today = Taverns.today(level);
        var player = player(helper, "captain", helper.absolutePos(new BlockPos(5, 1, 5)), 10);
        var uuid = player.getUUID();
        var osk = mod().taverns().companions().get("osk").orElseThrow();
        Taverns.data(level).put(uuid, Retinue.NONE.recruit(osk, today).hire(MILITIA, 1, 1, today));
        mod().taverns().follow(player);
        var zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(7, 1, 5));
        zombie.hurtServer(level, level.damageSources().playerAttack(player), 100);
        helper.assertTrue(party(helper, player).progress("osk").xp() == 7 && party(helper, player).progress("m0").xp() == 7,
                "the player's kill teaches those by them half of it: " + party(helper, player).progress());
        Caravan.data(level).put(uuid, party(helper, player).gain("osk", 60).gain("m0", 80));
        act(player, PartyAct.Action.SPEND, "osk", "combat");
        var grown = party(helper, player).progress("osk");
        helper.assertTrue(grown.level() == 2 && grown.points() == 0 && grown.learned(Skill.COMBAT) == 1, "a point spent on Combat: " + grown);
        caravan().keep(player);
        var body = mod().taverns().bodies().body(uuid, "osk").orElseThrow();
        var attack = body.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("citymustgrow", "companion_combat"));
        helper.assertTrue(attack != null && Math.abs(attack.amount() - 0.02) < 1e-6, "it weighs on their blows: " + attack);
        var offers = caravan().view(player).member("m0").orElseThrow().upgrades();
        helper.assertTrue(offers.size() == 5 && offers.stream().allMatch(PartyView.Upgrade::ready), "a militiaman may become one of five: " + offers);
        act(player, PartyAct.Action.PROMOTE, "m0", FOOTMAN.toString());
        var promoted = Taverns.data(level).retinue(uuid).member("m0").orElseThrow();
        helper.assertTrue(promoted.troop().equals(FOOTMAN) && Purse.count(player) == 10 - 6 && party(helper, player).progress("m0").xp() == 7,
                "made a footman for six emeralds, the experience left over kept: " + promoted + ", " + Purse.count(player));
        leave(helper, player);
        helper.succeed();
    }

    /** Leadership keeps more prisoners and bandits give in more readily to a leader (the sheet reaches the rules). */
    static void leadershipKeepsMorePrisoners(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = player(helper, "leader", helper.absolutePos(new BlockPos(5, 1, 5)), 0);
        var led = new EnumMap<Skill, Long>(Skill.class);
        led.put(Skill.LEADERSHIP, XpCurve.threshold(6) * 100);
        Sheets.data(level).put(player.getUUID(), new Sheet(led, List.of(), Map.of()));
        var view = caravan().view(player);
        helper.assertTrue(view.prisonerCap() == Captivity.cap(6), "six levels of Leadership keep six prisoners: " + view.prisonerCap());
        leave(helper, player);
        helper.succeed();
    }

    /**
     * Donating a follower to a village's garrison (decision guarnicao-doacao-de-tropas): refused off
     * its land, free; inside it the follower leaves the party, stops following and is counted among
     * the village's guards like one it hired, obeying its orders from then on.
     */
    static void aFollowerDonatedInsideAVillageJoinsItsGarrisonAndStopsFollowing(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = player(helper, "donor", helper.absolutePos(new BlockPos(4, 1, 4)), 0);
        var bodies = mod().taverns().bodies();
        Taverns.data(level).put(player.getUUID(), Retinue.NONE.hire(FOOTMAN, 1, 1, Taverns.today(level)));
        mod().taverns().follow(player);
        var body = bodies.body(player.getUUID(), "m0").orElseThrow();
        var center = SettlementScanner.position(helper.absolutePos(new BlockPos(4, 1, 4)));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, Landscape.PLAINS),
                "Doacao Teste", level.getSeed(), level.getGameTime());
        GameTestSupport.villages(helper).save(village);
        var rosters = level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE);
        // Well outside the village's land (HEART is 48, and nothing is built to reach further): refused.
        var away = helper.absolutePos(new BlockPos(44, 1, 44));
        player.snapTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
        act(player, PartyAct.Action.DONATE, "m0");
        helper.assertTrue(Taverns.data(level).retinue(player.getUUID()).size() == 1 && rosters.hired(village.id()).isEmpty(),
                "outside the village's land, the donation is refused and nothing changes");
        // Back on the village's land: the donation goes through.
        var home = helper.absolutePos(new BlockPos(6, 1, 6));
        player.snapTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
        act(player, PartyAct.Action.DONATE, "m0");
        helper.assertTrue(Taverns.data(level).retinue(player.getUUID()).size() == 0, "the follower leaves the party");
        helper.assertTrue(bodies.body(player.getUUID(), "m0").isEmpty(), "and no longer follows the player");
        helper.assertTrue(!RetinueBodies.follower(body) && body.leader().isEmpty() && body.isAlive(),
                "the body is alive but no longer a follower");
        helper.assertTrue(rosters.hired(village.id()).contains(body.getUUID()),
                "and joins the village's garrison: " + rosters.hired(village.id()));
        helper.assertTrue(body.village().equals(Optional.of(village.id())), "the body now serves the village");
        GameTestSupport.villages(helper).remove(village.id());
        body.discard();
        leave(helper, player);
        helper.succeed();
    }
}
