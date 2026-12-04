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

    /** Villagers this close to the rally point have arrived (vanilla stops a couple of blocks short). */
    private static final double SHELTERED = 3.5;
    private static final int FLEE_DISTANCE = 16;
    private static final int FLEE_HEIGHT = 7;
    private static final float FLEE_SPEED = 0.7f;

    private CivilianCommands() {
    }

    static void carryOut(CivilianOrder order, Villager villager) {
        switch (order) {
            case CivilianOrder.Shelter shelter -> shelter(villager, shelter.rally());
            case CivilianOrder.FleeFrom flee -> flee(villager, flee.danger());
        }
    }

    private static void shelter(Villager villager, Position rally) {
        var body = new VillagerBody(villager);
        if (!body.isNear(rally, SHELTERED)) {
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
