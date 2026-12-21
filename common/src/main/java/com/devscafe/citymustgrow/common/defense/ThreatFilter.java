package com.devscafe.citymustgrow.common.defense;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Which hostiles the village counts as a threat (R3.1). A mob that cannot get at the village is no
 * danger and must not sound alarms or send guards on a chase: one on a leash, riding
 * something, sealed in a cell (mob farm cells, cages, glass boxes: solid or glass on every side),
 * or down in a cave under the village (sixth playtest: villagers "saw" zombies through the ground,
 * ran for cover from them, and guards went and stood above them).
 */
public final class ThreatFilter {

    private ThreatFilter() {
    }

    public static boolean counts(Mob mob) {
        return mob.isAlive() && (mob instanceof Enemy || com.devscafe.citymustgrow.common.actor.Foes.outlaw(mob)) && !mob.isLeashed() && !mob.isPassenger()
                && !sealedIn(mob) && !buried(mob);
    }

    /** Solid ground this thick over a mob's head, anywhere up to the surface, is a cave's roof, not a house's. */
    static final int CAVE_ROOF = 3;

    /**
     * Whether the mob is underground: somewhere over its head, below the surface, there are
     * {@link #CAVE_ROOF} full blocks one on top of the other. A floor or a roof of a house is one
     * block thick, so a mob inside a building, however tall, is not buried.
     */
    public static boolean buried(Mob mob) {
        var level = mob.level();
        var head = mob.blockPosition().above();
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, head.getX(), head.getZ());
        int run = 0;
        var cursor = head.mutable();
        for (int y = head.getY() + 1; y < surface; y++) {
            cursor.setY(y);
            run = level.getBlockState(cursor).isCollisionShapeFullBlock(level, cursor) ? run + 1 : 0;
            if (run >= CAVE_ROOF) {
                return true;
            }
        }
        return false;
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
