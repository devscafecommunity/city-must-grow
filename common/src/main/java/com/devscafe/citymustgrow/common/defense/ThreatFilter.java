package com.devscafe.citymustgrow.common.defense;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

/**
 * Which hostiles the village counts as a threat (R3.1). A mob that cannot get at the village is no
 * danger and must not sound alarms or send guards on a chase: one on a leash, riding
 * something, or sealed in a cell (mob farm cells, cages, glass boxes: solid or glass on every side).
 */
public final class ThreatFilter {

    private ThreatFilter() {
    }

    public static boolean counts(Mob mob) {
        return mob.isAlive() && mob instanceof Enemy && !mob.isLeashed() && !mob.isPassenger()
                && !sealedIn(mob);
    }

    /** Every side (also used to tell villagers penned in a cell from free ones, R0.4) of the mob's two blocks (feet and head), and the block above, blocks movement. */
    public static boolean sealedIn(Mob mob) {
        var feet = mob.blockPosition();
        var head = feet.above();
        for (var side : Direction.Plane.HORIZONTAL) {
            if (!blocks(mob, feet.relative(side)) || !blocks(mob, head.relative(side))) {
                return false;
            }
        }
        return blocks(mob, head.above());
    }

    private static boolean blocks(Mob mob, BlockPos pos) {
        var state = mob.level().getBlockState(pos);
        return !state.getCollisionShape(mob.level(), pos).isEmpty();
    }
}
