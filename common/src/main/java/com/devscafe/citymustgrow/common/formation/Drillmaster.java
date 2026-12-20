package com.devscafe.citymustgrow.common.formation;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Foes;
import com.devscafe.citymustgrow.common.tavern.RetinueBodies;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle;
import com.devscafe.citymustgrow.core.formation.Movement;
import com.devscafe.citymustgrow.core.formation.Post;
import com.devscafe.citymustgrow.core.formation.Shape;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Puts one soldier's body where his post says and has it do what his orders say (decision formacoes
 * §5): walk to his place and face the front; fight what comes near his place and come back to it;
 * charge the nearest foe; keep his bow down, his shield up, his feet on the ground.
 */
final class Drillmaster {

    /**
     * Closer than this to his place he stands there: a walk ends at the middle of the block his place
     * is in, up to ~0.7 off a place between blocks.
     */
    static final double THERE = 1.5;
    /** A foe this close to his place is fought from it; farther, he lets it be and keeps his place. */
    static final double ENGAGE = Drill.REACH;
    /** On a charge he looks this far for a foe. */
    static final double CHARGE_SIGHT = 24;
    /** On a charge he never runs farther than this from his player. */
    static final double CHARGE_LEASH = 40;
    /** Farther from his place than this he runs to it. */
    private static final double RUN = 6;
    private static final double WALK_SPEED = 0.9;
    private static final double RUN_SPEED = 1.2;
    /** How long a step's orders last: past the next step (every half second), less than two. */
    static final long LASTS = 30;

    private Drillmaster() {
    }

    static void drill(Actor body, ServerPlayer player, Post post) {
        long until = body.level().getGameTime() + LASTS;
        var stance = post.stance();
        var drill = body.drill();
        if (!stance.fireAtWill()) {
            drill.holdFireUntil(until);
        }
        if (!stance.mounted()) {
            drill.onFootUntil(until);
        }
        if (stance.shape() == Shape.SHIELD_WALL && stance.movement() != Movement.CHARGE) {
            drill.shieldWallUntil(until);
        }
        body.followOrdersUntil(until);
        switch (stance.movement()) {
            case CHARGE -> charge(body, player);
            case FOLLOW -> {
                if (body.distanceTo(player) > RetinueBodies.CATCH_UP) {
                    var at = RetinueBodies.beside(player.level(), player.blockPosition());
                    body.getNavigation().stop();
                    body.setTarget(null);
                    body.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot(), 0);
                    return;
                }
                keep(body, post, until);
            }
            case HOLD -> keep(body, post, until);
        }
    }

    /** Holds his place: fights what comes near it, from it if he shoots; else goes back and faces the front. */
    private static void keep(Actor body, Post post, long until) {
        var place = new Vec3(post.at().x(), post.at().y(), post.at().z());
        body.drill().postUntil(place.x, place.z, until);
        if (body.holdsRangedWeapon()) {
            // A shooter in formation shoots from where he stands and chases nothing.
            body.holdGroundUntil(until);
        }
        var target = body.getTarget();
        boolean hearsFire = !body.holdsRangedWeapon() || !body.drill().holdsFire(body.level().getGameTime());
        if (target != null && target.isAlive() && hearsFire && target.distanceToSqr(place) <= ENGAGE * ENGAGE) {
            return;
        }
        if (target != null) {
            body.setTarget(null);
        }
        if (goesForHisHorse(body)) {
            // Told to mount: he walks to his horse first (the saddle's rules), then to his place.
            return;
        }
        double dx = place.x - body.getX();
        double dz = place.z - body.getZ();
        double away = Math.sqrt(dx * dx + dz * dz);
        if (away > THERE) {
            var stand = standOn((ServerLevel) body.level(), place);
            body.getNavigation().moveTo(stand.x, stand.y, stand.z, away > RUN ? RUN_SPEED : WALK_SPEED);
            return;
        }
        body.getNavigation().stop();
        body.drill().eyesFrontUntil(until);
        face(body, (float) post.facing());
    }

    /** Charges the nearest foe in sight, never too far from his player. */
    private static void charge(Actor body, ServerPlayer player) {
        double fromPlayer = body.distanceTo(player);
        var target = body.getTarget();
        if (fromPlayer > CHARGE_LEASH) {
            body.setTarget(null);
            body.getNavigation().moveTo(player, RUN_SPEED);
            return;
        }
        if (target != null && target.isAlive()) {
            return;
        }
        var level = (ServerLevel) body.level();
        var foe = level.getEntitiesOfClass(Mob.class, new AABB(body.blockPosition()).inflate(CHARGE_SIGHT),
                        mob -> mob.isAlive() && (mob instanceof Enemy && !(mob instanceof Creeper) || Foes.foe(body, mob)))
                .stream().min(Comparator.comparingDouble(body::distanceToSqr));
        foe.ifPresentOrElse(found -> body.setTarget((LivingEntity) found), () -> {
            if (fromPlayer > RetinueBodies.CATCH_UP / 4) {
                body.getNavigation().moveTo(player, WALK_SPEED);
            }
        });
    }

    private static boolean goesForHisHorse(Actor body) {
        return !body.isPassenger() && body.cavalry().lastDecision().action() == Saddle.Action.FETCH;
    }

    private static void face(Actor body, float facing) {
        body.setYRot(facing);
        body.setYHeadRot(facing);
        body.setYBodyRot(facing);
        if (body.getVehicle() instanceof Mob horse) {
            horse.setYRot(facing);
            horse.setYBodyRot(facing);
        }
    }

    /** A spot to stand on at {@code place}'s column, a few blocks up or down from it; the place itself if none. */
    static Vec3 standOn(ServerLevel level, Vec3 place) {
        var column = BlockPos.containing(place);
        for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
            var spot = column.above(dy);
            if (level.getBlockState(spot).isAir() && level.getBlockState(spot.above()).isAir()
                    && level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), Direction.UP)) {
                return new Vec3(place.x, spot.getY(), place.z);
            }
        }
        return place;
    }
}
