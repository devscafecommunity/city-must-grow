package com.devscafe.citymustgrow.common.actor;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Items;

/**
 * An archer actor's fight (R3.29): with a bow in hand it keeps its distance, draws (the vanilla
 * "using item" state, which the model shows as the bow pose) and looses a vanilla arrow, like a
 * skeleton. Out of range or sight it closes in, unless the defense posted it (on a tower, on the
 * wall): then it stays where it was put and waits for the target to come within range. With
 * arrows from its village's stock (the fletcher's) it looses twice as often.
 */
final class ActorBowGoal extends Goal {

    /** Shoots from up to this far. */
    private static final double RANGE = 15;
    /** A full draw, as a player's bow. */
    private static final int DRAW_TICKS = 20;
    private static final int COOLDOWN_TICKS = 20;
    private static final double SPEED = 1.0;

    private final Actor actor;
    private int cooldown;

    ActorBowGoal(Actor actor) {
        this.actor = actor;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        var target = actor.getTarget();
        return actor.combatant() && actor.isHolding(Items.BOW) && target != null && target.isAlive();
    }

    @Override
    public void stop() {
        actor.stopUsingItem();
        cooldown = 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        var target = actor.getTarget();
        if (target == null) {
            return;
        }
        actor.getLookControl().setLookAt(target, 30, 30);
        boolean sees = actor.getSensing().hasLineOfSight(target);
        boolean inRange = actor.distanceToSqr(target) <= RANGE * RANGE;
        if (!sees || !inRange) {
            actor.stopUsingItem();
            if (!actor.holdingGround()) {
                actor.getNavigation().moveTo(target, SPEED);
            }
            return;
        }
        actor.getNavigation().stop();
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (!actor.isUsingItem()) {
            actor.startUsingItem(actor.bowHand());
        } else if (actor.getTicksUsingItem() >= DRAW_TICKS) {
            actor.stopUsingItem();
            actor.performRangedAttack(target, 1.0f);
            // The village's own arrows, from its fletcher's: a full quiver, and no time lost cutting a shaft.
            cooldown = actor.drawVillageArrow() ? COOLDOWN_TICKS / 2 : COOLDOWN_TICKS;
        }
    }
}
