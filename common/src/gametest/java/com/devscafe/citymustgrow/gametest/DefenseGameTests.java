package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.defense.DefenseSavedData;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;

/**
 * Village defense in the real game, on the 48x8x48 {@code citymustgrow:defense_area} with the
 * village center in the middle, so neighbouring tests stay out of the village's reach.
 *
 * <p>The tests run in their own environment ({@code citymustgrow:defense}: noon, clear weather), so
 * in their own batch: villagers are awake, and the defense villages neither shadow the village
 * detection test (no new village within 96 blocks of another) nor pull other tests' villagers
 * to their rally points.
 *
 * <p>Hostiles are husks (they do not burn in daylight; the test server runs on normal difficulty)
 * and are kept still with NoAI, so the geometry of each scenario holds: the guards stand too far
 * away to notice the husk by themselves and only learn of it through the villagers.
 */
final class DefenseGameTests {

    private static final BlockPos CENTER = new BlockPos(24, 1, 24);
    /** Guards hold the rally point within this distance (the adapter's leash plus some slack). */
    private static final double RALLY_REACH = 8;
    /** Villagers count as gathered this close to the center. */
    private static final double GATHERED = 4.5;

    private DefenseGameTests() {
    }

    /**
     * Two golems by the center, a villager 11 blocks east, a husk 12 blocks further: the golems
     * are 23 blocks from it, beyond vanilla golem sight (16), so only the villager's warning can
     * send them. One golem kills the husk, the other never leaves the villagers.
     */
    static void guardsAnswerAVillagersWarning(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Atalaia Teste");
        var guards = List.of(helper.spawn(EntityType.IRON_GOLEM, CENTER.offset(-1, 0, -2)),
                helper.spawn(EntityType.IRON_GOLEM, CENTER.offset(-1, 0, 2)));
        var lookout = helper.spawn(EntityType.VILLAGER, CENTER.offset(10, 0, 0));
        var husk = helper.spawn(EntityType.HUSK, CENTER.offset(22, 0, 0));
        husk.setNoAi(true);
        husk.setPersistenceRequired();

        helper.succeedWhen(() -> {
            helper.assertFalse(husk.isAlive(), "the husk should have been killed by the guards");
            helper.assertTrue(husk.getLastHurtByMob() instanceof IronGolem, "a guard should have killed the husk");
            helper.assertTrue(guards.stream().anyMatch(golem -> isNear(helper, golem, RALLY_REACH)),
                    "one guard must stay with the villagers at the center");
            cleanUp(helper, village, List.of(guards.get(0), guards.get(1), lookout));
        });
    }

    /** Ringing the bell sounds the alarm: villagers gather at the bell and the guards hold it. */
    static void theBellGathersVillagersAndGuardsHoldTheRally(GameTestHelper helper) {
        buildFloor(helper);
        helper.setBlock(CENTER, Blocks.BELL);
        var village = foundVillage(helper, "Sino Teste");
        var villagers = List.of(helper.spawn(EntityType.VILLAGER, CENTER.offset(12, 0, 0)),
                helper.spawn(EntityType.VILLAGER, CENTER.offset(0, 0, -12)),
                helper.spawn(EntityType.VILLAGER, CENTER.offset(-10, 0, 8)));
        var golems = List.of(helper.spawn(EntityType.IRON_GOLEM, CENTER.offset(14, 0, 8)),
                helper.spawn(EntityType.IRON_GOLEM, CENTER.offset(-12, 0, -10)));
        helper.runAfterDelay(1, () -> ((BellBlock) Blocks.BELL)
                .attemptToRing(helper.getLevel(), helper.absolutePos(CENTER), Direction.NORTH));

        helper.succeedWhen(() -> {
            villagers.forEach(villager -> helper.assertTrue(isNear(helper, villager, GATHERED),
                    "every villager should gather at the bell"));
            helper.assertTrue(golems.stream().anyMatch(golem -> isNear(helper, golem, RALLY_REACH)),
                    "a guard should hold the rally point");
            cleanUp(helper, village, List.of(villagers.get(0), villagers.get(1), villagers.get(2), golems.get(0), golems.get(1)));
        });
    }

    /** {@code /citymustgrow debug alarm} works like the bell; {@code debug threats} reports. */
    static void alarmCommandGathersTheVillage(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Alarme Teste");
        var villager = helper.spawn(EntityType.VILLAGER, CENTER.offset(-12, 0, -6));
        helper.runAfterDelay(1, () -> helper.assertTrue(executeAt(helper, helper.absolutePos(CENTER), "citymustgrow debug alarm") == 1,
                "debug alarm should sound the nearest village's alarm"));

        helper.succeedWhen(() -> {
            helper.assertTrue(isNear(helper, villager, GATHERED), "the villager should gather at the center");
            helper.assertTrue(executeAt(helper, helper.absolutePos(CENTER), "citymustgrow debug threats") == 0,
                    "debug threats should report a defended village with no threats");
            cleanUp(helper, village, List.of(villager));
        });
    }

    /** A village big enough for a guard, with the iron for it, hires an iron golem. */
    static void aVillageHiresAGuardWithItsIron(GameTestHelper helper) {
        buildFloor(helper);
        var village = foundVillage(helper, "Ferro Teste");
        village.growPopulation(GuardRecruitment.VILLAGERS_PER_GUARD);
        village.stockpile().deposit(GuardRecruitment.IRON, GuardRecruitment.IRON_COST);
        villages(helper).save(village);
        var rosters = helper.getLevel().getDataStorage().computeIfAbsent(DefenseSavedData.TYPE);

        helper.succeedWhen(() -> {
            var hired = rosters.hired(village.id());
            helper.assertTrue(hired.size() == 1, "the village should have hired one guard, has " + hired);
            helper.assertTrue(village.stockpile().amount(GuardRecruitment.IRON) == 0, "the guard is paid with the iron");
            var golem = helper.getLevel().getEntity(hired.getFirst());
            helper.assertTrue(golem instanceof IronGolem && golem.isAlive() && isNear(helper, golem, 12),
                    "the hired guard should be an iron golem near the center");
            cleanUp(helper, village, List.of(Objects.requireNonNull(golem)));
        });
    }

    private static boolean isNear(GameTestHelper helper, Entity entity, double distance) {
        var center = helper.absolutePos(CENTER);
        double dx = entity.getX() - (center.getX() + 0.5);
        double dz = entity.getZ() - (center.getZ() + 0.5);
        return dx * dx + dz * dz <= distance * distance;
    }

    private static void buildFloor(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 0, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
    }

    private static Village foundVillage(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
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
}
