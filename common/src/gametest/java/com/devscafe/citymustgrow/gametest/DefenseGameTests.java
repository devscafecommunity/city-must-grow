package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.defense.DefenseSavedData;
import com.devscafe.citymustgrow.common.defense.LevelDefense;
import com.devscafe.citymustgrow.common.defense.ThreatFilter;
import com.devscafe.citymustgrow.common.persistence.NetworkSavedData;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.CivilianOrder;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.defense.GuardTactics;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.Entity;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;

/**
 * Village defense in the real game, on the 48x8x48 {@code citymustgrow:defense_area}.
 *
 * <p>The tests run in their own environment ({@code citymustgrow:defense}: noon, clear weather), so
 * in their own batch: villagers are awake, and the defense villages neither shadow the village
 * detection test (no new village within 96 blocks of another) nor pull other tests' villagers
 * to their rally points.
 *
 * <p>Tests of one batch stand side by side, 53 blocks apart, and every villager or golem belongs to
 * the nearest active village center. So each scenario keeps its center and its villagers well
 * inside its own ground; the one that cannot ({@link #guardsAnswerAVillagersWarning}, whose center
 * sits at the west edge) runs alone, in {@code citymustgrow:defense_solo} (same noon and weather).
 *
 * <p>Hostiles are husks (they do not burn in daylight; the test server runs on normal difficulty)
 * and are kept still with NoAI, so the geometry of each scenario holds.
 */
final class DefenseGameTests {

    private static final BlockPos CENTER = new BlockPos(24, 1, 24);
    /** Village center for the warning test, so the husk can stand far beyond golem sight. */
    private static final BlockPos WEST_CENTER = new BlockPos(4, 1, 24);
    /** A bell of the village, away from its center. */
    private static final BlockPos BELL = new BlockPos(40, 1, 8);
    /** Guards hold the rally point within this distance (the adapter's leash plus some slack). */
    private static final double RALLY_REACH = 8;
    /** Villagers count as gathered this close to the center. */
    private static final double GATHERED = 4.5;
    private static final ResourceId WATCHTOWER = ResourceId.parse("citymustgrow:watchtower");
    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final ResourceId ARCHER_TOWER = ResourceId.parse("citymustgrow:archer_tower");

    private DefenseGameTests() {
    }

    /**
     * Ringing a bell of the village sounds the alarm: villagers gather at the village center and
     * both hired guards hold it. The bell stands away from the center on purpose: vanilla villagers and
     * golems are drawn to bells (meeting points) by themselves, the center only by the alarm.
     */
    static void aBellSoundsTheAlarm(GameTestHelper helper) {
        buildFloor(helper);
        helper.setBlock(BELL, Blocks.BELL);
        var village = foundVillage(helper, "Sino Teste", CENTER);
        var villagers = List.of(GameTestSupport.townsfolk(helper, CENTER.offset(12, 0, 0)),
                GameTestSupport.townsfolk(helper, CENTER.offset(0, 0, -12)),
                GameTestSupport.townsfolk(helper, CENTER.offset(-10, 0, 8)));
        var golems = List.of(hireActorGuard(helper, village, CENTER.offset(14, 0, 8)),
                hireActorGuard(helper, village, CENTER.offset(-12, 0, -10)));
        helper.runAfterDelay(2, () -> ((BellBlock) Blocks.BELL)
                .attemptToRing(helper.getLevel(), helper.absolutePos(BELL), Direction.NORTH));

        helper.succeedWhen(() -> {
            villagers.forEach(villager -> helper.assertTrue(isNear(helper, villager, CENTER, GATHERED),
                    "every villager should gather at the village center"));
            golems.forEach(golem -> helper.assertTrue(isNear(helper, golem, CENTER, RALLY_REACH),
                    "the guards should hold the rally point"));
            cleanUp(helper, village, List.of(villagers.get(0), villagers.get(1), villagers.get(2), golems.get(0), golems.get(1)));
        });
    }

    /** {@code /citymustgrow debug alarm} works like the bell; {@code debug threats} reports. */
    static void alarmCommandGathersTheVillage(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Alarme Teste");
        var villager = GameTestSupport.townsfolk(helper, CENTER.offset(-12, 0, -6));
        helper.runAfterDelay(1, () -> helper.assertTrue(executeAt(helper, helper.absolutePos(CENTER), "citymustgrow debug alarm") == 1,
                "debug alarm should sound the nearest village's alarm"));

        helper.succeedWhen(() -> {
            helper.assertTrue(isNear(helper, villager, GATHERED), "the villager should gather at the center");
            helper.assertTrue(executeAt(helper, helper.absolutePos(CENTER), "citymustgrow debug threats") == 0,
                    "debug threats should report a defended village with no threats");
            cleanUp(helper, village, List.of(villager));
        });
    }

    /**
     * Half a minute after a settled village is first watched it gets its founding garrison, free
     * (its iron stays in stock): a guard actor for each round and a spotter, named after the village.
     */
    static void aFoundVillageGetsItsGarrison(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Ferro Teste", CENTER, false);
        // Ten people: the defense takes at most five of them (three guards, the spotter, the cleric).
        village.growPopulation(10);
        var people = inTheWorld(helper, village, CENTER.offset(-4, 0, -4));
        village.stockpile().deposit(GuardRecruitment.IRON, GuardRecruitment.IRON_COST);
        village.stockpile().deposit(ResourceId.parse("citymustgrow:bow_of_ash"), 1);
        villages(helper).save(village);
        var rosters = helper.getLevel().getDataStorage().computeIfAbsent(DefenseSavedData.TYPE);

        helper.runAfterDelay(LevelDefense.GARRISON_DELAY_TICKS - 100, () -> helper.assertTrue(
                rosters.hired(village.id()).isEmpty(), "the garrison should wait half a minute"));
        helper.succeedWhen(() -> {
            var hired = rosters.hired(village.id());
            helper.assertTrue(hired.size() == GuardTactics.ROUND_GUARDS,
                    "the village should have its " + GuardTactics.ROUND_GUARDS + " guards, has " + hired);
            helper.assertTrue(village.stockpile().amount(GuardRecruitment.IRON) == GuardRecruitment.IRON_COST,
                    "the founding garrison is free: the iron stays in stock");
            var guards = hired.stream().map(helper.getLevel()::getEntity).toList();
            guards.forEach(guard -> helper.assertTrue(guard instanceof Actor actor && actor.isAlive()
                            && isNear(helper, actor, 12) && actor.combatant(),
                    "every guard should be a fighting actor near the center, got " + (guard instanceof Actor actor
                            ? actor.persona() + " alive " + actor.isAlive() + " combatant " + actor.combatant() + " at "
                            + helper.relativePos(actor.blockPosition()) : String.valueOf(guard))));
            var archetypes = guards.stream().map(guard -> ((Actor) guard).persona().orElseThrow()).sorted().toList();
            // The founding garrison of a plains village: its culture's footmen and a hunter (decision arvores-de-tropas).
            helper.assertTrue(archetypes.equals(List.of(ResourceId.parse("citymustgrow:troop/plains/footman"),
                            ResourceId.parse("citymustgrow:troop/plains/footman"), ResourceId.parse("citymustgrow:troop/plains/hunter"))),
                    "the garrison is two soldiers and an archer of the plains: " + archetypes);
            helper.assertTrue(village.stockpile().amount(ResourceId.parse("citymustgrow:bow_of_ash")) == 0,
                    "the archer's bow comes from the village's stock");
            helper.assertTrue(guards.getFirst().getCustomName() != null
                            && guards.getFirst().getCustomName().getContents() instanceof TranslatableContents name
                            && name.getKey().equals(com.devscafe.citymustgrow.common.census.Offices.PERSON_OF_VILLAGE),
                    "a guard is named after the person it is and the village it serves");
            // Guards come from the people: three of the six took up the office, three are villagers still.
            helper.assertTrue(village.population() == 10 && village.census().serving().size() == 5,
                    "the guards, the spotter and the cleric are five of the ten people, serving " + village.census().serving());
            helper.assertTrue(guards.stream().allMatch(guard -> village.census().byBody(guard.getUUID()).isPresent()),
                    "every guard is an inhabitant");
            helper.assertTrue(people.stream().filter(Actor::townsfolk).count() == 5, "five are still of the people (no office)");
            var spotter = rosters.spotter(village.id()).map(helper.getLevel()::getEntity);
            helper.assertTrue(spotter.filter(Actor.class::isInstance).map(Actor.class::cast)
                            .flatMap(Actor::persona).equals(Optional.of(LevelDefense.SPOTTER)),
                    "the village should have a spotter");
            helper.assertTrue(village.census().byBody(spotter.orElseThrow().getUUID()).filter(person -> person.serving()).isPresent(),
                    "the spotter is one of the people");
            var cleric = village.census().serving().stream()
                    .filter(person -> person.office().map(Object::toString).equals(Optional.of("citymustgrow:cleric")))
                    .toList();
            helper.assertTrue(cleric.size() == 1, "the cleric is one of the people: " + village.census().serving());
            var all = new ArrayList<Entity>(guards);
            all.add(spotter.orElseThrow());
            all.addAll(people);
            cleric.forEach(person -> person.body().map(helper.getLevel()::getEntity).ifPresent(all::add));
            cleanUp(helper, village, all);
        });
    }

    /**
     * The warning scenario with an actor the village hired instead of golems (R3.31): the husk is 42
     * blocks away, far beyond the actor's own sight (follow range 24), so only the defense's
     * Utility AI, warned from villager to villager, can send it. Its center sits at the west edge too, so
     * it runs alone, in {@code citymustgrow:defense_solo_actor}: one edge-centered scenario per batch.
     *
     * <p>The village's guards have their home in it (the ground they stroll on off duty); under orders
     * it does not hold them ({@code ActorGameTests.aGuardUnderOrdersFightsBeyondItsHome}).
     */
    static void aHiredActorGuardAnswersAVillagersWarning(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Atalaia Ator Teste", WEST_CENTER);
        // Two guards, like the golem version: one answers, the other stays with the villagers.
        var guards = List.of(hireActorGuard(helper, village, WEST_CENTER.offset(0, 0, -2)),
                hireActorGuard(helper, village, WEST_CENTER.offset(0, 0, 2)));
        var lookouts = List.of(GameTestSupport.townsfolk(helper, WEST_CENTER.offset(10, 0, 4)),
                GameTestSupport.townsfolk(helper, WEST_CENTER.offset(21, 0, 4)),
                GameTestSupport.townsfolk(helper, WEST_CENTER.offset(32, 0, 4)));
        lookouts.forEach(lookout -> lookout.setNoAi(true));
        var husk = helper.spawn(EntityType.HUSK, WEST_CENTER.offset(42, 0, 0));
        husk.setNoAi(true);
        husk.setPersistenceRequired();

        var leftAlone = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (husk.isAlive() && helper.getTick() > 100
                    && guards.stream().noneMatch(guard -> isNear(helper, guard, WEST_CENTER, RALLY_REACH))) {
                leftAlone.set(true);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertFalse(husk.isAlive(), "the husk should have been killed by a hired actor");
            helper.assertTrue(husk.getLastHurtByMob() instanceof Actor, "a hired actor should be the one that killed it");
            helper.assertFalse(leftAlone.get(), "one actor must stay with the villagers at the center during the fight");
            helper.assertTrue(guards.stream().allMatch(Actor::hasHome), "the village's guards should have their home in it");
            // Step 4 of the progression: the village counts what threatened it (its need for security reads it).
            helper.assertTrue(village.lately(Incidents.Kind.HOSTILES_SEEN) >= 1, "the village should count the husk it saw");
            helper.assertTrue(village.lately(Incidents.Kind.HOSTILES_KILLED) >= 1,
                    "the village should count the husk its guard killed");
            cleanUp(helper, village, List.of(guards.get(0), guards.get(1), lookouts.get(0), lookouts.get(1), lookouts.get(2)));
        });
    }

    /**
     * A villager in danger runs to the nearest safe refuge: a built house of the village (a shelter
     * lot), not the far-away center. The husk stands next to the villager, away from the house.
     */
    static void aVillagerTakesRefugeInTheNearestHouse(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Abrigo Teste");
        var houseOrigin = new BlockPos(36, 0, 16);
        village.plan().add(new Lot(HOUSE, SettlementScanner.position(helper.absolutePos(houseOrigin)), 7, 7));
        villages(helper).save(village);
        var houseCenter = houseOrigin.offset(3, 1, 3);
        var villager = GameTestSupport.townsfolk(helper, new BlockPos(38, 1, 28));
        var husk = helper.spawn(EntityType.HUSK, new BlockPos(38, 1, 33));
        husk.setNoAi(true);
        husk.setPersistenceRequired();

        helper.succeedWhen(() -> {
            helper.assertTrue(isNear(helper, villager, houseCenter, GATHERED), "the villager should hide in the house");
            cleanUp(helper, village, List.of(villager, husk));
        });
    }

    /**
     * Sixth playtest: under alarm villagers hide in the houses at the heart of the village (its
     * keep), never out in its square. The village has three houses, two near its center and one at
     * its edge: the villager standing by the outer one still makes for one of the inner two, and
     * the one at the bell goes into the nearest house instead of staying by the bell.
     */
    static void underAlarmVillagersHideInTheHousesAtTheHeartOfTheVillage(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Casas Teste");
        var inner = new BlockPos(27, 0, 20);
        var second = new BlockPos(14, 0, 22);
        var outer = new BlockPos(38, 0, 38);
        for (var origin : List.of(inner, second, outer)) {
            village.plan().add(new Lot(HOUSE, SettlementScanner.position(helper.absolutePos(origin)), 5, 5));
        }
        villages(helper).save(village);
        var atTheEdge = GameTestSupport.townsfolk(helper, new BlockPos(40, 1, 35));
        var atTheBell = GameTestSupport.townsfolk(helper, CENTER.offset(0, 0, 2));
        helper.runAfterDelay(2, () -> helper.assertTrue(executeAt(helper, helper.absolutePos(CENTER),
                "citymustgrow debug alarm") == 1, "debug alarm should sound the village's alarm"));

        helper.succeedWhen(() -> {
            helper.assertTrue(isNear(helper, atTheBell, inner.offset(2, 1, 2), GATHERED),
                    "the villager at the bell should hide in the nearest house of the keep");
            helper.assertFalse(isNear(helper, atTheBell, CENTER, 2.5), "nobody should stay out in the square");
            helper.assertTrue(isNear(helper, atTheEdge, inner.offset(2, 1, 2), GATHERED)
                            || isNear(helper, atTheEdge, second.offset(2, 1, 2), GATHERED),
                    "the villager by the outer house should make for a house at the heart of the village");
            cleanUp(helper, village, List.of(atTheEdge, atTheBell));
        });
    }

    /**
     * Sixth playtest: a villager inside its house stays in while hostiles are round it, alarm or
     * not, instead of running out past them to the keep. The house has a roof, walls (the villager
     * does not see the husk outside) and an open doorway on the side of the keep: nothing but the
     * order keeps the villager in.
     */
    static void aVillagerAtHomeStaysInWhileHostilesAreRoundItsHouse(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Cerco Teste");
        var home = new BlockPos(36, 0, 16);
        var keep = new BlockPos(20, 0, 26);
        village.plan().add(new Lot(HOUSE, SettlementScanner.position(helper.absolutePos(home)), 7, 7));
        village.plan().add(new Lot(HOUSE, SettlementScanner.position(helper.absolutePos(keep)), 5, 5));
        villages(helper).save(village);
        BlockPos.betweenClosed(new BlockPos(36, 4, 16), new BlockPos(42, 4, 22))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
        BlockPos.betweenClosed(new BlockPos(36, 1, 16), new BlockPos(42, 3, 22)).forEach(pos -> {
            boolean wall = pos.getX() == 36 || pos.getX() == 42 || pos.getZ() == 16 || pos.getZ() == 22;
            boolean doorway = pos.getX() == 36 && pos.getZ() == 19 && pos.getY() <= 2;
            if (wall && !doorway) {
                helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE);
            }
        });
        var homeSpot = SettlementScanner.position(helper.absolutePos(home.offset(3, 1, 3)));
        var villager = GameTestSupport.townsfolk(helper, home.offset(3, 1, 3));
        var husk = helper.spawn(EntityType.HUSK, new BlockPos(39, 1, 25));
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        helper.runAfterDelay(2, () -> helper.assertTrue(executeAt(helper, helper.absolutePos(CENTER),
                "citymustgrow debug alarm") == 1, "debug alarm should sound the village's alarm"));
        var wentToTheKeep = new AtomicBoolean();
        var toldToStayIn = new java.util.concurrent.atomic.AtomicInteger();
        var strayed = new java.util.ArrayList<String>();
        helper.onEachTick(() -> {
            if (isNear(helper, villager, keep.offset(2, 1, 2), GATHERED)) {
                wentToTheKeep.set(true);
            }
            boolean told = defense(helper).report(village.id())
                    .filter(report -> report.alarm() && report.indoors() == 1
                            && report.civilians().contains(new CivilianOrder.Shelter(villager.getUUID(), homeSpot)))
                    .isPresent();
            if (told) {
                toldToStayIn.incrementAndGet();
            } else if (toldToStayIn.get() > 0 && strayed.size() < 3) {
                strayed.add(helper.relativePos(villager.blockPosition()).toShortString());
            }
        });

        helper.runAfterDelay(160, () -> {
            var report = defense(helper).report(village.id()).orElseThrow();
            villages(helper).remove(village.id());
            helper.assertTrue(report.alarm(), "the alarm should be on");
            helper.assertTrue(toldToStayIn.get() >= 120, "the villager, indoors, should be told to stay in its house all"
                    + " along; it was for " + toldToStayIn.get() + " ticks of 160, and first not at " + strayed + ": "
                    + report.civilians());
            helper.assertFalse(wentToTheKeep.get(), "the villager should not have run out past the husk to the keep");
            helper.assertTrue(isNear(helper, villager, home.offset(3, 1, 3), 6), "the villager should still be at home");
            clearAbove(helper, 4);
            cleanUp(helper, village, List.of(villager, husk));
            helper.succeed();
        });
    }

    /**
     * Sixth playtest: a zombie down in a cave under the village is no threat. The husk stands four
     * blocks from a villager with three solid blocks over its head: nobody is told to hide and no
     * threat is known. With one block over it (a house's roof, not a cave's), it is a threat and the
     * villager is told to get away from it.
     */
    static void aHostileDownInACaveIsNoThreat(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Caverna Teste");
        var villager = GameTestSupport.townsfolk(helper, new BlockPos(30, 1, 26));
        villager.setNoAi(true);
        var husk = helper.spawn(EntityType.HUSK, new BlockPos(30, 1, 30));
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        for (int y = 4; y <= 6; y++) {
            helper.setBlock(new BlockPos(30, y, 30), Blocks.STONE);
        }

        helper.runAfterDelay(40, () -> {
            var report = defense(helper).report(village.id()).orElseThrow();
            if (ThreatFilter.counts(husk) || !report.threats().isEmpty() || !report.civilians().isEmpty()) {
                villages(helper).remove(village.id());
            }
            helper.assertFalse(ThreatFilter.counts(husk), "a husk under three blocks of stone is down in a cave");
            helper.assertTrue(report.threats().isEmpty(), "the village should know no threat: " + report.threats());
            helper.assertTrue(report.civilians().isEmpty(), "nobody should hide from it: " + report.civilians());
            helper.setBlock(new BlockPos(30, 5, 30), Blocks.AIR);
            helper.setBlock(new BlockPos(30, 6, 30), Blocks.AIR);
        });
        helper.runAfterDelay(80, () -> {
            var report = defense(helper).report(village.id()).orElseThrow();
            villages(helper).remove(village.id());
            helper.assertTrue(ThreatFilter.counts(husk), "a husk under a roof one block thick is in a house: a threat");
            helper.assertTrue(report.civilians().stream().anyMatch(order -> order.civilian().equals(villager.getUUID())),
                    "the villager should be told to get away from it: " + report.civilians());
            clearAbove(helper, 6);
            cleanUp(helper, village, List.of(villager, husk));
            helper.succeed();
        });
    }

    /**
     * Sixth playtest: the spotter keeps moving. It walks the village's round without end, stopping
     * a few seconds at each point to look round (it used to stand half the time and cross to one
     * point a minute, two stops at most in this test's time): it walks a good way round the village
     * and stops at three points of the round or more.
     */
    static void theSpotterWalksItsRoundAndStopsToLookRound(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Vigia Teste");
        helper.assertTrue(executeAt(helper, helper.absolutePos(CENTER.offset(2, 0, 0)),
                "citymustgrow debug actor " + LevelDefense.SPOTTER) == 1, "debug actor should spawn a spotter");
        var spotter = helper.getEntities(ActorType.get(), CENTER.offset(2, 0, 0), 1).getFirst();
        helper.getLevel().getDataStorage().computeIfAbsent(DefenseSavedData.TYPE)
                .setSpotter(village.id(), Optional.of(spotter.getUUID()));
        var last = new java.util.concurrent.atomic.AtomicReference<>(spotter.position());
        var walked = new java.util.concurrent.atomic.AtomicReference<>(0.0);
        var stops = new java.util.concurrent.atomic.AtomicInteger();
        var standing = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (helper.getTick() % 10 != 0) {
                return;
            }
            double step = spotter.position().distanceTo(last.get());
            last.set(spotter.position());
            walked.set(walked.get() + step);
            // A stop is counted once, when it begins, and only out on the round.
            boolean still = step < 0.05 && !isNear(helper, spotter, CENTER, 12);
            if (still && !standing.get()) {
                stops.incrementAndGet();
            }
            standing.set(still);
        });

        helper.succeedWhen(() -> {
            helper.assertTrue(walked.get() >= 30, "the spotter should keep walking its round, walked " + walked.get());
            helper.assertTrue(stops.get() >= 3, "the spotter should stop to look round at the points of its round, stopped "
                    + stops.get());
            cleanUp(helper, village, List.of(spotter));
        });
    }

    /**
     * On a calm night the three hired guards walk their rounds: two out around the village, one
     * each way, the third on the inner round close to the center. Runs in {@code citymustgrow:night}.
     */
    static void guardsWalkTheirRoundsAtNight(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Ronda Teste");
        var guards = List.of(hireActorGuard(helper, village, CENTER.offset(0, 0, -2)),
                hireActorGuard(helper, village, CENTER.offset(0, 0, 2)),
                hireActorGuard(helper, village, CENTER.offset(2, 0, 0)));

        // Checked every tick, not at one: a hostile spawning in the dark may interrupt the rounds a while.
        helper.succeedWhen(() -> {
            helper.assertTrue(guards.stream().filter(guard -> !isNear(helper, guard, CENTER, 14)).count() >= 2,
                    "two guards should be out on the round around the village");
            helper.assertTrue(guards.stream().anyMatch(guard -> !isNear(helper, guard, CENTER, 6)
                            && isNear(helper, guard, CENTER, 14)),
                    "one guard should walk the inner round");
            cleanUp(helper, village, List.copyOf(guards));
        });
    }

    /**
     * A village with no guard of its own sounds its alarm; the calm village 40 blocks east, a friend
     * (affinity 1, the least for mutual defense), with two hired guards, lends one, which comes to
     * hold the village in trouble, and keeps the other.
     * Both centers sit at the edges, so it runs alone ({@code citymustgrow:defense_solo_reinforce}).
     */
    static void aNeighbourLendsAGuardToAVillageInTrouble(GameTestHelper helper) {
        buildFloor(helper);
        var needy = foundVillage(helper, "Aflita Teste", WEST_CENTER);
        var lenderCenter = WEST_CENTER.offset(40, 0, 0);
        var lender = foundVillage(helper, "Vizinha Teste", lenderCenter);
        var network = helper.getLevel().getDataStorage().computeIfAbsent(NetworkSavedData.TYPE);
        network.network().restoreAffinity(Link.between(needy.id(), lender.id()), 1);
        var guards = List.of(hireActorGuard(helper, lender, lenderCenter.offset(0, 0, -2)),
                hireActorGuard(helper, lender, lenderCenter.offset(0, 0, 2)));
        helper.runAfterDelay(1, () -> helper.assertTrue(
                executeAt(helper, helper.absolutePos(WEST_CENTER), "citymustgrow debug alarm") == 1,
                "debug alarm should sound the needy village's alarm"));

        helper.succeedWhen(() -> {
            helper.assertTrue(guards.stream().anyMatch(guard -> isNear(helper, guard, WEST_CENTER, RALLY_REACH)),
                    "a lent guard should hold the village in trouble");
            // The one kept patrols freely at home by day: it just must not have come too.
            helper.assertTrue(guards.stream().filter(guard -> isNear(helper, guard, WEST_CENTER, 20)).count() == 1,
                    "the neighbour lends one guard and keeps the other");
            network.network().forget(lender.id());
            network.network().forget(needy.id());
            villages(helper).remove(lender.id());
            cleanUp(helper, needy, List.copyOf(guards));
        });
    }

    /**
     * The crash of the first playtest: a village's only guard (an iron golem) dies while the village
     * still knows of a threat. The defense must go on with no guard at all, and the server with it.
     */
    static void aVillageOutlivesItsLastGuard(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Ultimo Guarda Teste");
        var golem = helper.spawn(EntityType.IRON_GOLEM, CENTER.offset(0, 0, 2));
        var villager = GameTestSupport.townsfolk(helper, CENTER.offset(6, 0, 0));
        villager.setNoAi(true);
        var husk = helper.spawn(EntityType.HUSK, CENTER.offset(12, 0, 0));
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        husk.setInvulnerable(true);

        helper.startSequence()
                .thenIdle(40) // the threat is reported to the golem and remembered
                .thenExecute(() -> golem.kill(helper.getLevel()))
                .thenIdle(60) // several defense steps with a known threat and no guard left
                .thenExecute(() -> {
                    helper.assertTrue(helper.getLevel().getServer().isRunning(), "the server must keep running");
                    cleanUp(helper, village, List.of(villager, husk));
                })
                .thenSucceed();
    }

        /** An actor of the guard persona at {@code relative}, on the village's roster as if it had hired it. */
    /**
     * The cleric heals a hurt villager at the rally point under alarm and the heal takes its
     * ingredient from the stock (R3.17, R3.18, R3.19).
     */
    static void theClericHealsAtTheRallyPointUnderAlarm(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Clerigo Teste");
        village.stockpile().deposit(com.devscafe.citymustgrow.core.defense.Healing.GLISTERING_MELON, 3);
        villages(helper).save(village);
        var cleric = clericOf(helper, village, CENTER.offset(1, 0, 1));
        var hurt = GameTestSupport.townsfolk(helper, CENTER.offset(3, 0, 0));
        hurt.setNoAi(true);
        hurt.setHealth(4);
        helper.runAfterDelay(1, () -> executeAt(helper, helper.absolutePos(CENTER), "citymustgrow debug alarm"));

        helper.succeedWhen(() -> {
            helper.assertTrue(hurt.getHealth() > 4, "the cleric should have healed the villager: " + hurt.getHealth());
            var left = villages(helper).find(village.id()).orElseThrow().stockpile()
                    .amount(com.devscafe.citymustgrow.core.defense.Healing.GLISTERING_MELON);
            helper.assertTrue(left < 3 && left >= 0, "a heal should use up an ingredient: " + left);
            cleanUp(helper, village, List.of(cleric, hurt));
        });
    }

    /** Without the ingredient the cleric heals nobody (R3.18). */
    static void aClericWithoutIngredientsHealsNobody(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Clerigo Sem Material");
        var cleric = clericOf(helper, village, CENTER.offset(1, 0, 1));
        var hurt = GameTestSupport.townsfolk(helper, CENTER.offset(3, 0, 0));
        hurt.setNoAi(true);
        hurt.setHealth(4);

        helper.runAfterDelay(120, () -> {
            helper.assertTrue(hurt.getHealth() <= 4.5f, "no ingredient: the villager must not be healed");
            cleanUp(helper, village, List.of(cleric, hurt));
            helper.succeed();
        });
    }

    /** An archer actor shoots a hostile with vanilla arrows that cannot be picked up (R3.29). */
    static void anArcherShootsArrowsThatCannotBePickedUp(GameTestHelper helper) {
        buildFloor(helper);
        var archer = actorOf(helper, "citymustgrow:archer", CENTER, net.minecraft.world.item.Items.BOW, null);
        var husk = helper.spawn(EntityType.HUSK, CENTER.offset(9, 0, 0));
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        archer.setTarget(husk);

        helper.succeedWhen(() -> {
            var arrows = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class,
                    new net.minecraft.world.phys.AABB(helper.absolutePos(CENTER)).inflate(24));
            helper.assertTrue(husk.getHealth() < husk.getMaxHealth() || !arrows.isEmpty(), "the archer should have shot");
            helper.assertTrue(!arrows.isEmpty() && arrows.stream().allMatch(arrow ->
                    arrow.pickup == net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED),
                    "its arrows can never be picked up");
            arrows.forEach(Entity::discard);
            archer.discard();
            husk.discard();
            BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 1, 47))
                    .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        });
    }

    /** A guard raises its shield (vanilla blocking) at a nearing target and lowers it to strike (R3.30). */
    static void aGuardRaisesItsShieldAtANearingTarget(GameTestHelper helper) {
        buildFloor(helper);
        var guard = actorOf(helper, "citymustgrow:guard", CENTER, net.minecraft.world.item.Items.IRON_SWORD,
                net.minecraft.world.item.Items.SHIELD);
        guard.setNoAi(false);
        var husk = helper.spawn(EntityType.HUSK, CENTER.offset(5, 0, 0));
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        guard.setTarget(husk);

        helper.succeedWhen(() -> {
            helper.assertTrue(guard.isUsingItem() && guard.getUsedItemHand() == net.minecraft.world.InteractionHand.OFF_HAND,
                    "the shield should be up");
            guard.discard();
            husk.discard();
            BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 1, 47))
                    .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        });
    }

    private static Actor actorOf(GameTestHelper helper, String id, BlockPos relative, net.minecraft.world.item.Item main,
                                 net.minecraft.world.item.Item off) {
        var equipment = new java.util.EnumMap<net.minecraft.world.entity.EquipmentSlot, net.minecraft.world.item.Item>(
                net.minecraft.world.entity.EquipmentSlot.class);
        equipment.put(net.minecraft.world.entity.EquipmentSlot.MAINHAND, main);
        if (off != null) {
            equipment.put(net.minecraft.world.entity.EquipmentSlot.OFFHAND, off);
        }
        var persona = new com.devscafe.citymustgrow.common.actor.Persona(ResourceId.parse(id), "x", 0, equipment, 1f, 30, 2,
                true, Optional.empty());
        var actor = helper.spawn(ActorType.get(), relative);
        actor.applyPersona(persona);
        return actor;
    }

    private static Actor clericOf(GameTestHelper helper, Village village, BlockPos relative) {
        var persona = new com.devscafe.citymustgrow.common.actor.Persona(ResourceId.parse("citymustgrow:cleric"),
                "citymustgrow.persona.cleric", 0xE8E2D0, java.util.Map.of(), 1f, 24, 0, false, Optional.empty());
        var cleric = helper.spawn(ActorType.get(), relative);
        cleric.applyPersona(persona);
        cleric.serve(village.id(), village.name(), persona);
        return cleric;
    }

    /**
     * A grown villager in the world for each of the village's people still without one, bound to
     * them as the census would (guards are enlisted from these). They stand still near {@code relative}.
     */
    private static List<Actor> inTheWorld(GameTestHelper helper, Village village, BlockPos relative) {
        var villagers = new ArrayList<Actor>();
        var census = village.census();
        for (var person : census.unbound()) {
            var villager = GameTestSupport.townsfolk(helper, relative.offset(villagers.size() % 3, 0, villagers.size() / 3));
            villager.setNoAi(true);
            census.bind(person.id(), villager.getUUID());
            villagers.add(villager);
        }
        return villagers;
    }

    private static Actor hireActorGuard(GameTestHelper helper, Village village, BlockPos relative) {
        return hireActorGuard(helper, village, relative, GuardRecruitment.GUARD_PERSONA.toString());
    }

    private static Actor hireActorGuard(GameTestHelper helper, Village village, BlockPos relative, String persona) {
        helper.assertTrue(executeAt(helper, helper.absolutePos(relative),
                "citymustgrow debug actor " + persona) == 1, "debug actor should spawn a guard");
        var guard = helper.getEntities(ActorType.get(), relative, 1).getFirst();
        helper.getLevel().getDataStorage().computeIfAbsent(DefenseSavedData.TYPE)
                .hire(village.id(), guard.getUUID(), helper.getLevel().getGameTime());
        return guard;
    }

    /**
     * A creeper near a villager is reported like any hostile (the villager shelters at the
     * center), but it is never a melee target: the guard never leaves the rally point for it and
     * the creeper is never hurt.
     */
    static void civiliansFleeACreeperWithoutGuardsEngagingIt(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Creeper Teste");
        var guard = helper.spawn(EntityType.IRON_GOLEM, CENTER.offset(0, 0, 2));
        // 12 blocks out, not at the edge: nearer its own center than any neighbouring test's.
        var villager = GameTestSupport.townsfolk(helper, CENTER.offset(12, 0, 0));
        var creeper = helper.spawn(EntityType.CREEPER, CENTER.offset(12, 0, 4));
        creeper.setNoAi(true);
        creeper.setPersistenceRequired();

        helper.succeedWhen(() -> {
            helper.assertTrue(isNear(helper, villager, GATHERED), "the villager should shelter at the center");
            helper.assertTrue(creeper.isAlive() && creeper.getHealth() >= creeper.getMaxHealth(),
                    "the creeper should never be engaged");
            helper.assertTrue(isNear(helper, guard, RALLY_REACH), "the guard should never leave the rally point for it");
            cleanUp(helper, village, List.of(guard, villager, creeper));
        });
    }

    /**
     * A watchtower lot sees far and needs no relay chain of villagers: with no villager anywhere
     * near a husk well beyond a guard's own sight, a guard still answers, because the tower
     * reports the husk directly to the whole village.
     */
    static void aWatchtowerWarnsOfADistantHostile(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Atalaia Posto Teste");
        village.plan().add(new Lot(WATCHTOWER, SettlementScanner.position(helper.absolutePos(CENTER.offset(10, 0, 0))), 1, 1));
        villages(helper).save(village);
        var guards = List.of(hireActorGuard(helper, village, CENTER.offset(0, 0, -2)),
                hireActorGuard(helper, village, CENTER.offset(0, 0, 2)));
        var husk = helper.spawn(EntityType.HUSK, CENTER.offset(20, 0, 0));
        husk.setNoAi(true);
        husk.setPersistenceRequired();

        helper.succeedWhen(() -> {
            helper.assertFalse(husk.isAlive(), "the husk should have been killed by a guard the tower warned");
            helper.assertTrue(husk.getLastHurtByMob() instanceof Actor, "a guard should have killed the husk");
            cleanUp(helper, village, List.of(guards.get(0), guards.get(1)));
        });
    }

    /**
     * RP.1: on a calm day a hired archer climbs the village's archer tower (the shipped template)
     * and stands on its post, instead of keeping to the town hall; a plain guard does not take it.
     */
    static void anArcherClimbsItsTowerAndHoldsThePost(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Torre Arqueiro Teste");
        var towerOrigin = CENTER.offset(8, 0, -3);
        var template = helper.getLevel().getStructureManager()
                .get(net.minecraft.resources.Identifier.parse("citymustgrow:archer_tower")).orElseThrow();
        var size = template.getSize();
        var absolute = helper.absolutePos(towerOrigin);
        template.placeInWorld(helper.getLevel(), absolute, absolute,
                new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),
                helper.getLevel().getRandom(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        village.plan().add(new Lot(ARCHER_TOWER, SettlementScanner.position(absolute), size.getX(), size.getZ()));
        villages(helper).save(village);
        int postY = absolute.getY() + size.getY() - 1;
        var archer = hireActorGuard(helper, village, CENTER.offset(2, 0, 4), "citymustgrow:archer");
        var guard = hireActorGuard(helper, village, CENTER.offset(-2, 0, 4));

        helper.succeedWhen(() -> {
            helper.assertTrue(archer.blockPosition().getY() >= postY
                            && isNear(helper, archer, towerOrigin.offset(size.getX() / 2, 0, size.getZ() / 2), size.getZ()),
                    "the archer should stand on the top of its tower, is at " + archer.blockPosition());
            helper.assertTrue(guard.blockPosition().getY() < postY, "a plain guard should not take the post");
            cleanUp(helper, village, List.of(archer, guard));
            BlockPos.betweenClosed(towerOrigin, towerOrigin.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1))
                    .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        });
    }

    /**
     * R3.6 and R3.5: a guard away (in a chunk nobody has loaded) keeps its place on the roster; one
     * that dies is struck off, counted as lost and replaced at once, though the village hired a
     * guard moments ago and would otherwise wait a day.
     */
    static void aGuardAwayKeepsItsPlaceAndAFallenOneIsReplacedFirst(GameTestHelper helper) {
        buildFloor(helper);
        var level = helper.getLevel();
        var village = foundVillage(helper, "Baixas Teste");
        village.growPopulation(6);
        // The replacement is enlisted from the village's people.
        var people = inTheWorld(helper, village, CENTER.offset(-4, 0, -4));
        village.stockpile().deposit(GuardRecruitment.IRON, 40);
        villages(helper).save(village);
        var rosters = level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE);
        var away = UUID.randomUUID();
        rosters.takeBack(village.id(), away);
        var fallen = hireActorGuard(helper, village, CENTER.offset(0, 0, 2));
        fallen.kill(level);

        helper.succeedWhen(() -> {
            var hired = rosters.hired(village.id());
            helper.assertTrue(hired.contains(away), "a guard away should keep its place, roster " + hired);
            helper.assertFalse(hired.contains(fallen.getUUID()), "the fallen guard should be struck off");
            helper.assertTrue(rosters.lost(village.id()) == 1, "the village should count one guard lost");
            helper.assertTrue(rosters.unreplaced(village.id()) == 0 && hired.size() == 2,
                    "the fallen guard should be replaced at once, roster " + hired);
            var all = new ArrayList<Entity>(hired.stream().map(level::getEntity).filter(Objects::nonNull).toList());
            all.addAll(people);
            cleanUp(helper, village, all);
        });
    }

    /** R3.6: a guard whose village is gone is taken in by the village it stands in. */
    static void aGuardWhoseVillageIsGoneIsTakenIn(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Acolhe Teste");
        var orphan = actorOf(helper, GuardRecruitment.GUARD_PERSONA.toString(), CENTER.offset(3, 0, 0),
                net.minecraft.world.item.Items.IRON_SWORD, null);
        var persona = new com.devscafe.citymustgrow.common.actor.Persona(GuardRecruitment.GUARD_PERSONA, "x", 0,
                java.util.Map.of(), 1f, 30, 2, true, Optional.empty());
        orphan.serve(new VillageId(UUID.randomUUID()), "Vila Perdida", persona);
        var rosters = helper.getLevel().getDataStorage().computeIfAbsent(DefenseSavedData.TYPE);

        helper.succeedWhen(() -> {
            helper.assertTrue(rosters.hired(village.id()).contains(orphan.getUUID()), "the village should take the guard in");
            helper.assertTrue(orphan.village().equals(Optional.of(village.id())), "the guard should serve its new village");
            cleanUp(helper, village, List.of(orphan));
        });
    }

    /** R3.5: out of danger, a hurt golem guard is repaired with an iron ingot from the stock. */
    static void aHurtGolemGuardIsRepairedWithIronFromTheStock(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Ferro Teste");
        village.stockpile().deposit(GuardRecruitment.IRON, 5);
        villages(helper).save(village);
        var golem = helper.spawn(EntityType.IRON_GOLEM, CENTER.offset(0, 0, 3));
        helper.getLevel().getDataStorage().computeIfAbsent(DefenseSavedData.TYPE).takeBack(village.id(), golem.getUUID());
        golem.setHealth(golem.getMaxHealth() - 40);
        float hurt = golem.getHealth();

        helper.succeedWhen(() -> {
            long iron = villages(helper).find(village.id()).orElseThrow().stockpile().amount(GuardRecruitment.IRON);
            helper.assertTrue(golem.getHealth() >= hurt + 25 && iron <= 4,
                    "the golem should be repaired with iron, health " + golem.getHealth() + ", iron " + iron);
            cleanUp(helper, village, List.of(golem));
        });
    }

    /**
     * Decision §4: past its founding garrison a village enlists only at a strategist's table, up to
     * what its level allows (a hamlet: 4) and its people (at most half). Used, the table shows its garrison.
     */
    static void aStrategistsTableLetsTheVillageFieldGuardsPastItsGarrison(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Mesa Teste");
        village.growPopulation(10);
        villages(helper).save(village);
        var defense = defense(helper);
        helper.assertTrue(defense.guardCap(village) == GuardTactics.ROUND_GUARDS,
                "without a table only the garrison, got " + defense.guardCap(village));
        var table = CENTER.offset(3, 0, 3);
        helper.setBlock(table, com.devscafe.citymustgrow.common.defense.StrategistTableBlocks.block());
        var garrison = defense.garrison(helper.absolutePos(table));
        helper.assertTrue(garrison.isPresent() && garrison.get().village().equals("Mesa Teste") && garrison.get().cap() == 4
                        && garrison.get().population() == village.population() && !garrison.get().alarm(),
                "the table shows the village's garrison: " + garrison);
        helper.assertTrue(defense.guardCap(village) == 4, "a hamlet with a table may field 4, got " + defense.guardCap(village));
        helper.setBlock(table, net.minecraft.world.level.block.Blocks.AIR);
        defense.garrison(helper.absolutePos(table));
        helper.assertTrue(defense.guardCap(village) == GuardTactics.ROUND_GUARDS, "the table broken, only the garrison again");
        cleanUp(helper, village, List.of());
        helper.succeed();
    }

    /** R3.13: a player who kills a hostile the village watches earns standing with it. */
    static void aPlayerWhoKillsAHostileEarnsStanding(GameTestHelper helper) {
        buildFloor(helper);
        var level = helper.getLevel();
        var village = foundVillage(helper, "Defesa Teste");
        var husk = helper.spawn(EntityType.HUSK, CENTER.offset(8, 0, 0));
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        var player = GameTestSupport.connectPlayer(helper, "defender");
        var at = helper.absolutePos(CENTER.offset(0, 0, -6));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        // After the village has watched the husk for a step or two.
        helper.runAfterDelay(30, () -> husk.hurtServer(level, level.damageSources().playerAttack(player), 1_000f));
        var trader = new com.devscafe.citymustgrow.core.trade.TraderId(player.getUUID());

        helper.succeedWhen(() -> {
            var standing = com.devscafe.citymustgrow.common.trade.Markets.ledger(level).standing(village.id(), trader);
            helper.assertTrue(standing.points() + standing.pending() >= LevelDefense.DEFENSE_POINTS,
                    "the defender should earn standing, has " + standing);
            level.getServer().getPlayerList().remove(player);
            cleanUp(helper, village, List.of(husk));
        });
    }

    private static boolean isNear(GameTestHelper helper, Entity entity, double distance) {
        return isNear(helper, entity, CENTER, distance);
    }

    private static boolean isNear(GameTestHelper helper, Entity entity, BlockPos relativeCenter, double distance) {
        var center = helper.absolutePos(relativeCenter);
        double dx = entity.getX() - (center.getX() + 0.5);
        double dz = entity.getZ() - (center.getZ() + 0.5);
        return dx * dx + dz * dz <= distance * distance;
    }

    private static LevelDefense defense(GameTestHelper helper) {
        return CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(helper.getLevel().dimension())
                .orElseThrow().defense();
    }

    /** Takes away what a test built above the floor, up to {@code height}. */
    private static void clearAbove(GameTestHelper helper, int height) {
        BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(47, height, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
    }

    private static void buildFloor(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 0, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
    }

    private static Village foundVillage(GameTestHelper helper, String name) {
        return foundVillage(helper, name, CENTER);
    }

    private static Village foundVillage(GameTestHelper helper, String name, BlockPos relativeCenter) {
        return foundVillage(helper, name, relativeCenter, true);
    }

    /**
     * A village at the center; {@code garrisoned}: as if it already had its founding garrison, so
     * no guards turn up half a minute in, besides the ones the test sets.
     */
    private static Village foundVillage(GameTestHelper helper, String name, BlockPos relativeCenter, boolean garrisoned) {
        var level = helper.getLevel();
        var village = foundUngarrisoned(helper, name, relativeCenter);
        if (garrisoned) {
            level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE).markGarrisoned(village.id(), level.getGameTime());
        }
        return village;
    }

    private static Village foundUngarrisoned(GameTestHelper helper, String name, BlockPos relativeCenter) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(relativeCenter));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, Landscape.PLAINS),
                name, level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        return village;
    }

    /**
     * Removes the village, the entities and the blocks: the next batch reuses this ground, and a
     * bell left behind would become a village there (and block the detection test's own).
     */
    private static void cleanUp(GameTestHelper helper, Village village, List<Entity> entities) {
        villages(helper).remove(village.id());
        entities.forEach(Entity::discard);
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 1, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
    }

    /**
     * Player feedback: works kept going on while a slime attacked the village. A slime is an
     * {@link net.minecraft.world.entity.monster.Enemy} like any other hostile (R3.1), so its hired
     * guard should hear of it exactly as it would of a zombie or a husk: {@link ThreatFilter#counts}
     * keeps it a threat, and the village's report lists it, which is what {@link LevelDefense#calmFor}
     * reads to hold works back while a threat is known.
     */
    static void aSlimeIsAThreatLikeAnyOtherHostile(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Gosma Teste");
        var guard = hireActorGuard(helper, village, CENTER.offset(4, 0, 0));
        var slime = helper.spawn(EntityType.SLIME, CENTER.offset(8, 0, 0));
        slime.setNoAi(true);
        slime.setPersistenceRequired();

        helper.runAfterDelay(40, () -> {
            var report = defense(helper).report(village.id()).orElseThrow();
            if (!ThreatFilter.counts(slime) || report.threats().isEmpty()) {
                villages(helper).remove(village.id());
            }
            helper.assertTrue(ThreatFilter.counts(slime), "a slime out in the open is a threat, like any other hostile");
            helper.assertTrue(report.threats().stream().anyMatch(threat -> threat.id().equals(slime.getUUID())),
                    "the guard should know of the slime, as it would of a zombie: " + report.threats());
            cleanUp(helper, village, List.of(guard, slime));
            helper.succeed();
        });
    }
}
