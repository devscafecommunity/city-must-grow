package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.core.village.DayPlan;
import java.util.EnumSet;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.Vec3;

/**
 * The day of one of the people ({@link DayPlan}): to bed at night, to the workstation in working
 * hours (for those with a trade), to the bell in the afternoon; free (strolling, talking) the rest of
 * the time. In bed it sleeps; at the workstation it works (restocks its offers once a day, now and then
 * the trade's sound); by the bell it drifts about. Orders of the defense (take shelter) come first.
 */
final class RoutineGoal extends Goal {

    private static final double SPEED = 0.55;
    /** Close enough to lie down in the bed (vanilla: 2 blocks). */
    private static final double AT_BED = 2.0;
    /** Close enough to the workstation to work at it. */
    private static final double AT_WORK = 2.5;
    /** Close enough to the bell to be at the square. */
    private static final double AT_BELL = 6.0;
    private static final int REPATH_TICKS = 40;
    private static final int WORK_SOUND_CHANCE = 400;

    private final Actor actor;
    private int repath;

    RoutineGoal(Actor actor) {
        this.actor = actor;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return actor.townsfolk() && !actor.underOrders() && !actor.isSleeping() && destination().isPresent();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        repath = 0;
    }

    @Override
    public void stop() {
        actor.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        var part = part();
        var to = destination().orElse(null);
        if (to == null || !(actor.level() instanceof ServerLevel level)) {
            return;
        }
        double near = switch (part) {
            case SLEEP -> AT_BED;
            case WORK -> AT_WORK;
            default -> AT_BELL;
        };
        boolean there = actor.position().closerThan(Vec3.atBottomCenterOf(to), near);
        if (!there) {
            if (--repath <= 0 || actor.getNavigation().isDone()) {
                repath = REPATH_TICKS;
                actor.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, SPEED);
            }
            return;
        }
        switch (part) {
            case SLEEP -> {
                actor.getNavigation().stop();
                var bed = level.getBlockState(to);
                if (bed.getBlock() instanceof BedBlock && !bed.getValue(BedBlock.OCCUPIED)) {
                    actor.startSleeping(to);
                }
            }
            case WORK -> {
                actor.getNavigation().stop();
                actor.getLookControl().setLookAt(Vec3.atCenterOf(to));
                actor.atWork(level);
                if (actor.getRandom().nextInt(WORK_SOUND_CHANCE) == 0) {
                    actor.playWorkSound();
                }
            }
            default -> {
                // Drifts about the square, like villagers gathered at the bell.
                if (actor.getNavigation().isDone() && actor.getRandom().nextInt(60) == 0) {
                    var spot = to.offset(actor.getRandom().nextInt(9) - 4, 0, actor.getRandom().nextInt(9) - 4);
                    actor.getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, SPEED * 0.8);
                }
            }
        }
    }

    private DayPlan.Part part() {
        long time = actor.level().getDayTime();
        return actor.lodgings().job().isPresent() ? DayPlan.at(time) : DayPlan.forSomeoneOfNoTrade(time);
    }

    /** Where the person should be now, if anywhere in particular. */
    private Optional<BlockPos> destination() {
        var lodgings = actor.lodgings();
        return switch (part()) {
            case SLEEP -> lodgings.home();
            case WORK -> lodgings.job();
            case MEET -> lodgings.meeting();
            default -> Optional.empty();
        };
    }
}
