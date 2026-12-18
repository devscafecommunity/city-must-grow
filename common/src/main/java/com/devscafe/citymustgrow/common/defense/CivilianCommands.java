package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.core.defense.CivilianOrder;
import com.devscafe.citymustgrow.core.village.Position;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

/**
 * Carries out an order given to one of the people: it walks with its own navigation (doors and
 * all), and while the order holds its day (bed, work, bell) waits ({@link Actor#followOrdersUntil}).
 */
final class CivilianCommands {

    /** People this close to their refuge have arrived. */
    private static final double SHELTERED = 3.5;
    /** One staying in their house is kept this close to the middle of it. */
    private static final double STAYING_IN = 2.0;
    private static final int FLEE_DISTANCE = 16;
    private static final int FLEE_HEIGHT = 7;
    private static final double WALK_SPEED = 0.6;
    private static final double FLEE_SPEED = 0.75;
    /** An order holds this long, renewed while the village gives it (the defense steps every half second). */
    private static final long ORDER_TICKS = 40;

    private CivilianCommands() {
    }

    /** On the way to the refuge. */
    static void carryOut(CivilianOrder order, Actor villager) {
        carryOut(order, villager, false);
    }

    /**
     * {@code stayingIn}: the refuge is the house the person is already in. They are kept near the
     * middle of it, away from the door: left to themselves people stroll out of a doorway three
     * blocks away, and once outside they have to run for another house.
     */
    static void carryOut(CivilianOrder order, Actor villager, boolean stayingIn) {
        villager.followOrdersUntil(villager.level().getGameTime() + ORDER_TICKS);
        switch (order) {
            case CivilianOrder.Shelter shelter when stayingIn -> stayIn(villager, shelter.rally());
            case CivilianOrder.Shelter shelter -> walkTo(villager, shelter.rally(), SHELTERED, WALK_SPEED);
            case CivilianOrder.FleeFrom flee -> flee(villager, flee.danger());
        }
    }

    /**
     * Keeps someone in their house, near the middle of it: a walk elsewhere is called off, and one who
     * strayed is turned back. Asked every tick ({@code LevelDefense.holdIndoors}).
     */
    static void stayIn(Actor villager, Position spot) {
        villager.followOrdersUntil(villager.level().getGameTime() + ORDER_TICKS);
        if (near(villager, spot, STAYING_IN)) {
            villager.getNavigation().stop();
        } else {
            walkTo(villager, spot, 0, WALK_SPEED);
        }
    }

    private static void walkTo(Actor villager, Position to, double near, double speed) {
        if (near > 0 && near(villager, to, near)) {
            return;
        }
        var target = villager.getNavigation().getTargetPos();
        boolean going = target != null && !villager.getNavigation().isDone()
                && target.distSqr(DefenseScan.blockPos(to)) <= 2;
        if (!going) {
            villager.getNavigation().moveTo(to.x() + 0.5, to.y(), to.z() + 0.5, speed);
        }
    }

    private static boolean near(Actor villager, Position spot, double distance) {
        return villager.position().distanceToSqr(spot.x() + 0.5, spot.y(), spot.z() + 0.5) <= distance * distance;
    }

    private static void flee(Actor villager, Position danger) {
        var away = LandRandomPos.getPosAway(villager, FLEE_DISTANCE, FLEE_HEIGHT, Vec3.atBottomCenterOf(
                DefenseScan.blockPos(danger)));
        if (away != null) {
            villager.getNavigation().moveTo(away.x, away.y, away.z, FLEE_SPEED);
        }
    }
}
