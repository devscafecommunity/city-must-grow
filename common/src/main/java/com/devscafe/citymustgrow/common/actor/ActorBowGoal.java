package com.devscafe.citymustgrow.common.actor;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * An archer actor's fight (R3.29): with a bow (or a crossbow: slower, harder hitting) in hand it keeps its distance, draws (the vanilla
 * "using item" state, which the model shows as the bow pose) and looses a vanilla arrow, like a
 * skeleton. Out of range or sight it closes in, unless the defense posted it (on a tower, on the
 * wall): then it stays where it was put and waits for the target to come within range. With
 * arrows from its village's stock (the fletcher's) it looses twice as often. Ordered to hold fire
 * (decision formacoes) it does not draw.
 */
final class ActorBowGoal extends Goal {

    /** Shoots from up to this far. */
    private static final double RANGE = 15;
    /** A full draw, as a player's bow. */
    private static final int DRAW_TICKS = 20;
    private static final int COOLDOWN_TICKS = 20;
    /** A crossbow is spanned slower, and loaded again slower, than a bow is drawn. */
    private static final int CROSSBOW_DRAW_TICKS = 25;
    private static final int CROSSBOW_COOLDOWN_TICKS = 35;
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
        return actor.combatant() && actor.holdsRangedWeapon() && target != null && target.isAlive()
                && !actor.drill().holdsFire(actor.level().getGameTime());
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
        boolean crossbow = actor.holdsCrossbow();
        if (!actor.isUsingItem()) {
            actor.startUsingItem(actor.bowHand());
        } else if (actor.getTicksUsingItem() >= (crossbow ? CROSSBOW_DRAW_TICKS : DRAW_TICKS)) {
            actor.stopUsingItem();
            actor.performRangedAttack(target, 1.0f);
            // The village's own arrows, from its fletcher's: a full quiver, and no time lost cutting a shaft.
            int rest = crossbow ? CROSSBOW_COOLDOWN_TICKS : COOLDOWN_TICKS;
            cooldown = actor.drawVillageArrow() ? rest / 2 : rest;
        }
    }
}
