package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.work.WorkerBody;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathComputationType;

/**
 * One of the village's own actors (its builder) doing a task. It walks with its navigation and
 * keeps off its idle stroll while it works. A worker that makes no headway for
 * {@link #STUCK_STEPS} steps (no path up a cliff, round a river, into a walled lot) steps over to
 * the nearest dry standing spot by the target instead of standing there forever (second
 * playtest: works stayed at 0%).
 */
public final class ActorBody implements WorkerBody {

    private static final double WALK_SPEED = 0.7;
    /** Half a minute of task steps (one every half second) without getting closer. */
    static final int STUCK_STEPS = 60;
    /** Orders last this long, renewed by every step: the actor does not stroll off between two. */
    private static final long ORDERS_TICKS = 40;
    private static final int SPOT_RANGE = 3;
    /** Targets up to this many blocks above the ground beside them (rock faces) are reachable. */
    private static final int MAX_STEP_DOWN = 2;

    private final Actor actor;
    private Position lastTarget;
    private double bestDistance = Double.MAX_VALUE;
    private int stuckSteps;

    public ActorBody(Actor actor) {
        this.actor = actor;
    }

    /** The actor doing the task. */
    public Actor actor() {
        return actor;
    }

    @Override
    public Position position() {
        return SettlementScanner.position(actor.blockPosition());
    }

    @Override
    public void walkTo(Position target) {
        actor.followOrdersUntil(actor.level().getGameTime() + ORDERS_TICKS);
        if (!target.equals(lastTarget)) {
            lastTarget = target;
            bestDistance = Double.MAX_VALUE;
            stuckSteps = 0;
        }
        double distance = position().distanceSquared(target);
        if (distance < bestDistance - 1) {
            bestDistance = distance;
            stuckSteps = 0;
        } else if (++stuckSteps >= STUCK_STEPS) {
            stepOver(target);
            stuckSteps = 0;
            return;
        }
        if (actor.getNavigation().isDone()) {
            var standAt = standingSpotNear(new BlockPos(target.x(), target.y(), target.z()));
            actor.getNavigation().moveTo(standAt.getX() + 0.5, standAt.getY(), standAt.getZ() + 0.5, WALK_SPEED);
        }
    }

    /**
     * Where to walk for a target: the target itself if one can stand there, else a free block beside
     * it at its height or up to {@link #MAX_STEP_DOWN} lower (a trunk, a rock face), as a villager
     * does ({@link VillagerBody}): a path into a solid block is never found, and a gatherer stood
     * where it was until the site was given up.
     */
    private BlockPos standingSpotNear(BlockPos target) {
        var level = actor.level();
        if (standable(level, target)) {
            return target;
        }
        return Direction.Plane.HORIZONTAL.stream()
                .map(target::relative)
                .flatMap(beside -> IntStream.rangeClosed(0, MAX_STEP_DOWN).mapToObj(beside::below))
                .filter(spot -> standable(level, spot))
                .min(java.util.Comparator.comparingDouble(spot -> spot.distSqr(actor.blockPosition())))
                .orElse(target);
    }

    @Override
    public boolean isNear(Position target, double distance) {
        return position().distanceSquared(target) <= distance * distance;
    }

    /**
     * To the dry spot nearest the target a body can stand on, looking ever wider (a lot filled with
     * its own walls has no room by its middle); failing that, on top of the target's column.
     */
    private void stepOver(Position target) {
        var level = actor.level();
        var center = new BlockPos(target.x(), target.y(), target.z());
        var spot = IntStream.of(SPOT_RANGE, 2 * SPOT_RANGE, 3 * SPOT_RANGE).boxed()
                .flatMap(range -> BlockPos.betweenClosedStream(center.offset(-range, -range, -range),
                                center.offset(range, range, range))
                        .map(BlockPos::immutable)
                        .filter(pos -> standable(level, pos))
                        .min((a, b) -> Double.compare(a.distSqr(center), b.distSqr(center)))
                        .stream())
                .findFirst()
                .orElseGet(() -> level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center));
        actor.getNavigation().stop();
        actor.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
    }

    private static boolean standable(Level level, BlockPos spot) {
        return level.getBlockState(spot).isPathfindable(PathComputationType.LAND)
                && level.getBlockState(spot.above()).isPathfindable(PathComputationType.LAND)
                && level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), Direction.UP)
                && !level.getFluidState(spot).is(Fluids.WATER) && !level.getFluidState(spot.below()).is(Fluids.WATER);
    }
}
