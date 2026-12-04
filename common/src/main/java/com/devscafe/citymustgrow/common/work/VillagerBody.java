package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.work.WorkerBody;
import java.util.Comparator;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.pathfinder.PathComputationType;

/**
 * A vanilla villager seen as a {@link WorkerBody}. Walking goes through the villager's own Brain
 * (the {@code walk_target} memory), so vanilla path finding and door handling do the moving.
 *
 * <p>Work targets are often solid (a tree trunk, a rock face): the villager is sent to a free
 * block beside them, at their height or up to two blocks lower, since vanilla path finding cannot
 * always resolve a path into a solid block. Distances count height, so a block high up a cliff
 * is not "near" a villager standing under it.
 */
public final class VillagerBody implements WorkerBody {

    private static final float WALK_SPEED = 0.6f;
    private static final int CLOSE_ENOUGH = 1;
    /** Targets up to this many blocks above the ground beside them (rock faces) are reachable. */
    private static final int MAX_STEP_DOWN = 2;

    private final Villager villager;

    public VillagerBody(Villager villager) {
        this.villager = villager;
    }

    @Override
    public Position position() {
        return SettlementScanner.position(villager.blockPosition());
    }

    @Override
    public void walkTo(Position target) {
        var standAt = standingSpotNear(new BlockPos(target.x(), target.y(), target.z()));
        villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(standAt, WALK_SPEED, CLOSE_ENOUGH));
    }

    @Override
    public boolean isNear(Position target, double distance) {
        return position().distanceSquared(target) <= distance * distance;
    }

    private BlockPos standingSpotNear(BlockPos target) {
        if (canStandAt(target)) {
            return target;
        }
        return Direction.Plane.HORIZONTAL.stream()
                .map(target::relative)
                .flatMap(beside -> IntStream.rangeClosed(0, MAX_STEP_DOWN).mapToObj(beside::below))
                .filter(this::canStandAt)
                .min(Comparator.comparingDouble(spot -> spot.distSqr(villager.blockPosition())))
                .orElse(target);
    }

    private boolean canStandAt(BlockPos pos) {
        var level = villager.level();
        return level.getBlockState(pos).isPathfindable(PathComputationType.LAND)
                && level.getBlockState(pos.above()).isPathfindable(PathComputationType.LAND)
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }
}
