package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.common.work.VillagerBody;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.CivilianOrder;
import com.devscafe.citymustgrow.core.village.Position;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

/**
 * Carries out a villager's order through its own Brain ({@code walk_target}), like physical work
 * does, so vanilla path finding and doors do the moving.
 */
final class CivilianCommands {

    /** Villagers this close to their refuge have arrived (vanilla stops a couple of blocks short). */
    private static final double SHELTERED = 3.5;
    /** A villager staying in its house is kept this close to the middle of it. */
    private static final double STAYING_IN = 2.0;
    private static final int FLEE_DISTANCE = 16;
    private static final int FLEE_HEIGHT = 7;
    private static final float FLEE_SPEED = 0.7f;

    private CivilianCommands() {
    }

    /** The villager is on its way to its refuge. */
    static void carryOut(CivilianOrder order, Villager villager) {
        carryOut(order, villager, false);
    }

    /**
     * {@code stayingIn}: the refuge is the house the villager is already in. It is kept near the
     * middle of it, away from the door: left to itself a villager strolls out of a doorway three
     * blocks away, and once outside it has to run for another house.
     */
    static void carryOut(CivilianOrder order, Villager villager, boolean stayingIn) {
        switch (order) {
            case CivilianOrder.Shelter shelter when stayingIn -> stayIn(villager, shelter.rally());
            case CivilianOrder.Shelter shelter -> shelter(villager, shelter.rally(), SHELTERED);
            case CivilianOrder.FleeFrom flee -> flee(villager, flee.danger());
        }
    }

    /**
     * Keeps a villager in its house, near the middle of it. A walk its own mind set off on that
     * leads away from the middle (a stroll, the way to its work or to the bell) is called off, or
     * turned back to the middle if it has already strayed. Asked every tick
     * ({@code LevelDefense.holdIndoors}): between two of the village's orders, half a second apart,
     * a villager got to the doorway three blocks away and out of it.
     */
    static void stayIn(Villager villager, Position spot) {
        var brain = villager.getBrain();
        var body = new VillagerBody(villager);
        boolean leaving = brain.getMemory(MemoryModuleType.WALK_TARGET)
                .map(target -> SettlementScanner.position(target.getTarget().currentBlockPosition()))
                .filter(target -> target.distanceSquared(spot) > STAYING_IN * STAYING_IN)
                .isPresent();
        if (body.isNear(spot, STAYING_IN)) {
            if (leaving) {
                brain.eraseMemory(MemoryModuleType.WALK_TARGET);
            }
        } else if (leaving || !brain.hasMemoryValue(MemoryModuleType.WALK_TARGET)) {
            body.walkTo(spot);
        }
    }

    private static void shelter(Villager villager, Position rally, double near) {
        var body = new VillagerBody(villager);
        if (!body.isNear(rally, near)) {
            body.walkTo(rally);
        }
    }

    private static void flee(Villager villager, Position danger) {
        var away = LandRandomPos.getPosAway(villager, FLEE_DISTANCE, FLEE_HEIGHT, Vec3.atBottomCenterOf(
                DefenseScan.blockPos(danger)));
        if (away != null) {
            villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(away, FLEE_SPEED, 0));
        }
    }
}
