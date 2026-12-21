package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * The mod's own actor ({@code citymustgrow:actor}) in the real game, on the 48x8x48
 * {@code citymustgrow:defense_area}: personas from the shipped data pack, the plain mob melee,
 * and what a crowd of them costs per tick (spike R3.24).
 */
final class ActorGameTests {

    private static final BlockPos CENTER = new BlockPos(24, 1, 24);
    private static final double NEAR = 24;
    /** Spike R3.24(f): how many actors the tick-cost test spawns. */
    static final int CROWD = 100;
    private static final int WARM_UP_TICKS = 40;
    private static final int MEASURED_TICKS = 200;
    /** Generous: a whole tick (50 ms) on average; the number that matters is the one logged. */
    private static final double TICK_BUDGET_MS = 50;

    private ActorGameTests() {
    }

    /** {@code debug actor citymustgrow:guard} spawns an actor that wears the guard persona. */
    static void aGuardWearsItsPersona(GameTestHelper helper) {
        buildFloor(helper);
        var guard = spawn(helper, "citymustgrow:guard", CENTER);

        helper.assertTrue(guard.persona().equals(Optional.of(ResourceId.parse("citymustgrow:guard"))),
                "the actor should remember its persona");
        helper.assertTrue(guard.getMainHandItem().is(Items.IRON_SWORD) && guard.getOffhandItem().is(Items.SHIELD),
                "a guard holds a sword and a shield");
        helper.assertTrue(guard.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)
                && guard.getItemBySlot(EquipmentSlot.CHEST).is(Items.CHAINMAIL_CHESTPLATE), "a guard wears its armor");
        helper.assertTrue((guard.clothesColor() & 0xFFFFFF) == 0x3C5A8C, "a guard is dressed in blue");
        helper.assertTrue(Math.abs(guard.getAttributeValue(Attributes.SCALE) - 1.05) < 1e-6, "a guard stands taller");
        helper.assertTrue(guard.getMaxHealth() == 30 && guard.getHealth() == 30, "a guard starts at full, higher health");
        helper.assertTrue(guard.getCustomName() != null
                        && guard.getCustomName().getContents() instanceof TranslatableContents name
                        && name.getKey().equals("citymustgrow.persona.guard"),
                "a guard is named by its persona");
        // Never a villager (population, beds, trades): Actor is no AbstractVillager, the compiler checks it.
        cleanUp(helper, List.of(guard));
        helper.succeed();
    }

    /**
     * One of the people in a fenced pen walks out by its gate and shuts it behind (playtest
     * 2026-12-19: vanilla path-finding takes a closed gate for a fence, and yards and fields shut in
     * whoever was inside).
     */
    static void oneOfThePeopleWalksOutOfAPenByItsGateAndShutsIt(GameTestHelper helper) {
        buildFloor(helper);
        int low = 18;
        int high = 30;
        var gate = new BlockPos(24, 1, low);
        for (int x = low; x <= high; x++) {
            for (int z = low; z <= high; z++) {
                if (x == low || x == high || z == low || z == high) {
                    helper.setBlock(new BlockPos(x, 1, z), Blocks.OAK_FENCE);
                }
            }
        }
        helper.setBlock(gate, Blocks.OAK_FENCE_GATE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, net.minecraft.core.Direction.NORTH));
        var person = GameTestSupport.townsfolk(helper, CENTER);
        var out = helper.absolutePos(new BlockPos(24, 1, 8));
        helper.onEachTick(() -> {
            if (helper.getTick() % 10 == 0) {
                person.followOrdersUntil(helper.getLevel().getGameTime() + 20);
                if (person.getNavigation().isDone()) {
                    person.getNavigation().moveTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5, 1.0);
                }
            }
        });

        helper.succeedWhen(() -> {
            // Out: past the gate's line, on the other side of it from the pen's middle.
            double inside = helper.absolutePos(CENTER).getZ() + 0.5 - (helper.absolutePos(gate).getZ() + 0.5);
            double now = person.getZ() - (helper.absolutePos(gate).getZ() + 0.5);
            helper.assertTrue(now * inside < 0 && Math.abs(now) > 1,
                    "the person should have walked out of the pen by its gate, is at " + person.blockPosition());
            helper.assertFalse(helper.getBlockState(gate).getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN),
                    "the gate should be shut again behind the person");
            cleanUp(helper, List.of(person));
        });
    }

    /** A guard fights a hostile with the plain mob melee: sword damage, swing and all. */
    static void aGuardKillsAHusk(GameTestHelper helper) {
        buildFloor(helper);
        var guard = spawn(helper, "citymustgrow:guard", CENTER);
        var husk = helper.spawn(EntityType.HUSK, CENTER.offset(6, 0, 0));
        husk.setNoAi(true);
        husk.setPersistenceRequired();

        helper.succeedWhen(() -> {
            helper.assertFalse(husk.isAlive(), "the guard should have killed the husk");
            helper.assertTrue(husk.getLastHurtByMob() instanceof Actor, "the guard should be the one that killed it");
            cleanUp(helper, List.of(guard));
        });
    }

    /**
     * Sixth playtest: a guard under orders fights beyond its home. The home is the ground it strolls
     * on off duty; vanilla melee drops, every tick, a target that stands outside it, so a guard sent
     * after a husk far from its village's bell stood in front of it. Here the home is four blocks
     * wide and the husk ten away: the order (a target, as the defense gives it) is carried out.
     */
    static void aGuardUnderOrdersFightsBeyondItsHome(GameTestHelper helper) {
        buildFloor(helper);
        var guard = spawn(helper, "citymustgrow:guard", CENTER);
        guard.setHomeTo(helper.absolutePos(CENTER), 4);
        var husk = helper.spawn(EntityType.HUSK, CENTER.offset(10, 0, 0));
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        helper.onEachTick(() -> {
            if (husk.isAlive() && helper.getTick() % 10 == 0) {
                guard.followOrdersUntil(helper.getLevel().getGameTime() + 20);
                guard.setTarget(husk);
            }
        });

        helper.succeedWhen(() -> {
            helper.assertFalse(husk.isAlive(), "the guard should have gone out of its home and killed the husk");
            helper.assertTrue(husk.getLastHurtByMob() instanceof Actor, "the guard should be the one that killed it");
            cleanUp(helper, List.of(guard));
        });
    }

    /** Non-combatant personas keep out of fights: a settler leaves a husk next to it alone. */
    static void aSettlerNeverPicksAFight(GameTestHelper helper) {
        buildFloor(helper);
        var settler = spawn(helper, "citymustgrow:settler", CENTER);
        var husk = helper.spawn(EntityType.HUSK, CENTER.offset(3, 0, 0));
        husk.setNoAi(true);
        husk.setPersistenceRequired();

        helper.runAtTickTime(100, () -> {
            helper.assertTrue(husk.isAlive() && husk.getHealth() >= husk.getMaxHealth(), "the settler should not fight");
            helper.assertTrue(settler.getTarget() == null, "the settler should have no target");
            cleanUp(helper, List.of(settler, husk));
            helper.succeed();
        });
    }

    /**
     * Spike R3.24(f): a hundred guards on one test ground, alone in their batch
     * ({@code citymustgrow:actor_benchmark}). Logs the server's mean tick time before and while
     * they live; fails only past a whole tick, so the log line is the actual result.
     */
    static void aHundredActorsTickWithinBudget(GameTestHelper helper) {
        buildFloor(helper);
        var server = helper.getLevel().getServer();
        long baseline = server.getAverageTickTimeNanos();
        helper.assertTrue(executeAt(helper, helper.absolutePos(CENTER), "citymustgrow debug actor citymustgrow:guard " + CROWD)
                == CROWD, "debug actor should spawn the crowd");

        helper.runAtTickTime(WARM_UP_TICKS + MEASURED_TICKS, () -> {
            // Only the crowd it spawned: a village left over by another test may have raised a guard nearby.
            var actors = helper.getEntities(ActorType.get(), CENTER, NEAR * 2).stream()
                    .filter(actor -> actor.village().isEmpty())
                    .toList();
            double meanMs = mean(server.getTickTimesNanos()) / 1e6;
            CityMustGrow.LOG.info("[spike R3.24] {} actors: mean server tick {} ms (baseline {} ms)", actors.size(),
                    String.format("%.2f", meanMs), String.format("%.2f", baseline / 1e6));
            helper.assertTrue(actors.size() == CROWD, "all " + CROWD + " actors should be alive, are " + actors.size());
            helper.assertTrue(meanMs < TICK_BUDGET_MS, "a hundred actors should fit in a tick, took " + meanMs + " ms");
            cleanUp(helper, List.copyOf(actors));
            helper.succeed();
        });
    }

    private static double mean(long[] tickNanos) {
        return Arrays.stream(tickNanos).filter(nanos -> nanos > 0).average().orElse(0);
    }

    private static Actor spawn(GameTestHelper helper, String persona, BlockPos relative) {
        var pos = helper.absolutePos(relative);
        helper.assertTrue(executeAt(helper, pos, "citymustgrow debug actor " + persona) == 1,
                "debug actor should spawn a " + persona);
        return helper.getEntities(ActorType.get(), relative, 2).stream().findFirst()
                .orElseThrow(() -> helper.assertionException(Component.literal("no actor spawned at " + relative)));
    }

    private static void buildFloor(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 0, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
    }

    /** Actors are persistent: they must go, or the next batch on this ground finds them. */
    private static void cleanUp(GameTestHelper helper, List<? extends Entity> entities) {
        entities.forEach(Entity::discard);
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 1, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
    }
}
