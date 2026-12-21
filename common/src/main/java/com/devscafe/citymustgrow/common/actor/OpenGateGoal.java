package com.devscafe.citymustgrow.common.actor;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Opens the fence gate on the way and shuts it again once through, as {@code OpenDoorGoal} does a
 * door ({@link ActorNavigation} routes through closed gates). A gate left open lets the animals of
 * a pen out, so it is shut behind, a second after.
 */
public final class OpenGateGoal extends Goal {

    /** How near the gate's middle (squared, flat) one must be to lay a hand on it. */
    private static final double REACH_SQR = 2.25;
    /** How long a gate stays open behind one who went through. */
    private static final int HELD_OPEN_TICKS = 20;

    private final Mob mob;
    private BlockPos gate = BlockPos.ZERO;
    private float towardsX;
    private float towardsZ;
    private boolean passed;
    private int heldOpen;

    public OpenGateGoal(Mob mob) {
        this.mob = mob;
    }

    @Override
    public boolean canUse() {
        var path = mob.getNavigation().getPath();
        if (path == null || path.isDone()) {
            return false;
        }
        for (int i = path.getNextNodeIndex(); i < Math.min(path.getNextNodeIndex() + 2, path.getNodeCount()); i++) {
            var node = path.getNode(i);
            var at = new BlockPos(node.x, node.y, node.z);
            if (mob.distanceToSqr(at.getX() + 0.5, mob.getY(), at.getZ() + 0.5) <= REACH_SQR
                    && ActorNavigation.isClosedGate(mob.level().getBlockState(at))) {
                gate = at;
                return true;
            }
        }
        return false;
    }

    @Override
    public void start() {
        passed = false;
        heldOpen = HELD_OPEN_TICKS;
        towardsX = (float) (gate.getX() + 0.5 - mob.getX());
        towardsZ = (float) (gate.getZ() + 0.5 - mob.getZ());
        setOpen(true);
    }

    @Override
    public boolean canContinueToUse() {
        return heldOpen > 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        float x = (float) (gate.getX() + 0.5 - mob.getX());
        float z = (float) (gate.getZ() + 0.5 - mob.getZ());
        // Past the gate's middle, the way it was going: through.
        passed |= towardsX * x + towardsZ * z < 0.0F;
        // Through it, or gone another way: the gate is shut again a second after.
        if (passed || mob.getNavigation().isDone()) {
            heldOpen--;
        }
    }

    @Override
    public void stop() {
        setOpen(false);
    }

    private void setOpen(boolean open) {
        var level = mob.level();
        var state = level.getBlockState(gate);
        if (!(state.getBlock() instanceof FenceGateBlock) || state.getValue(FenceGateBlock.OPEN) == open
                || state.getValue(FenceGateBlock.POWERED)) {
            return;
        }
        level.setBlock(gate, state.setValue(FenceGateBlock.OPEN, open), 10);
        level.playSound(null, gate, open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS, 1.0F,
                level.getRandom().nextFloat() * 0.1F + 0.9F);
        level.gameEvent(mob, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, gate);
    }
}
