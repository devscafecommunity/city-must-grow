package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.common.work.VillagerBody;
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
            case CivilianOrder.Shelter shelter -> shelter(villager, shelter.rally(), stayingIn ? STAYING_IN : SHELTERED);
            case CivilianOrder.FleeFrom flee -> flee(villager, flee.danger());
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
