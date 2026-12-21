package com.devscafe.citymustgrow.common.actor;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * How the people find their way: as a villager does, but a closed fence gate is a door to them
 * ({@link OpenGateGoal} opens it as they come to it). Vanilla path-finding sees a closed gate as a
 * fence: the villages' yards, pens and fields shut in whoever was inside (playtest 2026-12-19), and
 * a garrison's yard could only be left by its gate.
 */
public final class ActorNavigation extends GroundPathNavigation {

    public ActorNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new GateNodeEvaluator();
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    /** Whether the block is a fence gate one may open by hand: closed, and held shut by no redstone. */
    public static boolean isClosedGate(BlockState state) {
        return state.getBlock() instanceof FenceGateBlock && !state.getValue(FenceGateBlock.OPEN)
                && !state.getValue(FenceGateBlock.POWERED);
    }

    /** A closed gate reads as a wooden door: walked through by those who open doors. */
    static final class GateNodeEvaluator extends WalkNodeEvaluator {

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            if (canOpenDoors() && isClosedGate(context.level().getBlockState(new BlockPos(x, y, z)))) {
                return PathType.DOOR_WOOD_CLOSED;
            }
            return super.getPathType(context, x, y, z);
        }
    }
}
