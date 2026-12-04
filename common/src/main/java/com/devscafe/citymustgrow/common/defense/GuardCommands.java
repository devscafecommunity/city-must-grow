package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.core.defense.GuardOrder;
import com.devscafe.citymustgrow.core.village.Position;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;

/**
 * Carries out a guard's order on an actor guard or a vanilla iron golem: their own goals still do the fighting
 * (melee, chasing a target); orders only choose the target and where to walk. A golem holding the
 * rally point may fight whatever comes close but is called back when it strays too far.
 */
final class GuardCommands {

    /** A threat this close is attacked at once; farther away the golem first walks towards it. */
    private static final double ENGAGE_RANGE = 16;
    /** How far a rally guard may stray from the rally point while fighting. */
    private static final double LEASH = 6;
    /** A mustering golem keeps fighting a target this close, or it would be hit from behind. */
    private static final double SELF_DEFENSE_RANGE = 4;
    private static final double ARRIVED = 2.5;
    private static final double RUN = 0.9;
    private static final double WALK = 0.7;

    private GuardCommands() {
    }

    /** Orders hold this long on an actor: two defense steps, so one missed step does not set it loose. */
    private static final long ORDER_HOLD_TICKS = 2L * LevelDefense.STEP_TICKS;

    static void carryOut(GuardOrder order, PathfinderMob golem, ServerLevel level) {
        if (golem instanceof Actor actor && !(order instanceof GuardOrder.Patrol)) {
            actor.followOrdersUntil(level.getGameTime() + ORDER_HOLD_TICKS);
        }
        switch (order) {
            case GuardOrder.Intercept intercept -> intercept(golem, intercept, level);
            case GuardOrder.Muster muster -> muster(golem, muster.point());
            case GuardOrder.Escort escort -> walkTo(golem, escort.at(), WALK);
            case GuardOrder.HoldRally hold -> holdRally(golem, hold.rally());
            case GuardOrder.Round round -> walkTo(golem, round.waypoint(), WALK);
            case GuardOrder.Rest rest -> walkTo(golem, rest.at(), WALK);
            case GuardOrder.Patrol patrol -> {
                // Vanilla life: strolling around the village, defending what it sees.
            }
        }
    }

    private static void intercept(PathfinderMob golem, GuardOrder.Intercept order, ServerLevel level) {
        if (level.getEntity(order.threat()) instanceof LivingEntity threat && threat.isAlive()
                && golem.distanceTo(threat) <= ENGAGE_RANGE) {
            golem.setTarget(threat);
            return;
        }
        walkTo(golem, order.at(), RUN);
    }

    private static void muster(PathfinderMob golem, Position point) {
        var target = golem.getTarget();
        if (target != null && golem.distanceTo(target) > SELF_DEFENSE_RANGE) {
            golem.setTarget(null);
        }
        walkTo(golem, point, RUN);
    }

    private static void holdRally(PathfinderMob golem, Position rally) {
        if (distance(golem, rally) > LEASH) {
            golem.setTarget(null);
            walkTo(golem, rally, WALK);
        }
    }

    private static void walkTo(PathfinderMob golem, Position target, double speed) {
        if (distance(golem, target) > ARRIVED) {
            golem.getNavigation().moveTo(target.x() + 0.5, target.y(), target.z() + 0.5, speed);
        }
    }

    private static double distance(PathfinderMob golem, Position target) {
        return Math.sqrt(golem.blockPosition().distSqr(new BlockPos(target.x(), target.y(), target.z())));
    }
}
