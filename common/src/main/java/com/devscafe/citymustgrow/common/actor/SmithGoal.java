package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.common.smith.SmithWork;
import com.devscafe.citymustgrow.core.village.DayPlan;
import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * A weaponsmith's working hours at its forge ({@link SmithWork}): while it has a weapon to make and
 * a whole shop to make it in, it goes from station to station instead of standing at its
 * workstation. Night, the bell and the defense's orders come first; the job waits, saved.
 */
final class SmithGoal extends Goal {

    private final Actor actor;
    private boolean busy;

    SmithGoal(Actor actor) {
        this.actor = actor;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return actor.level() instanceof ServerLevel level && actor.townsfolk() && !actor.child() && !actor.underOrders()
                && !actor.isSleeping() && actor.getVillagerData().profession().is(VillagerProfession.WEAPONSMITH)
                && actor.jobSite().isPresent() && DayPlan.at(level.getDayTime()) == DayPlan.Part.WORK
                && SmithWork.ready(level, actor);
    }

    @Override
    public boolean canContinueToUse() {
        return busy && canUse();
    }

    @Override
    public void start() {
        busy = true;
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
        if (actor.level() instanceof ServerLevel level) {
            busy = SmithWork.tick(level, actor);
        }
    }
}
