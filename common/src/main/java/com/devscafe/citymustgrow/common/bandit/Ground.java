package com.devscafe.citymustgrow.common.bandit;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Where on the ground bandits can stand, and spots out of a player's sight (decision bandidos-e-desvantagem §3.3). */
final class Ground {

    /** A band is met this far behind the player, at least... */
    static final int NEAR = 28;
    /** ...and at most. */
    static final int FAR = 40;
    private static final int[] TURNS = {0, 30, -30, 60, -60, 90, -90};

    private Ground() {
    }

    /** How far up and down from where it is asked a spot to stand on is looked for. */
    static final int REACH = 6;

    /**
     * The spot to stand on at column ({@code x}, {@code z}) nearest height {@code y} (from {@link #REACH}
     * above down to as far below): dry, two blocks of room, sturdy ground. Never the surface's
     * heightmap, which a roof (a GameTest's barriers, a cave's) would fool.
     */
    static Optional<BlockPos> stand(ServerLevel level, int x, int y, int z) {
        if (!level.isLoaded(new BlockPos(x, y, z))) {
            return Optional.empty();
        }
        for (int dy = REACH; dy >= -REACH; dy--) {
            var feet = new BlockPos(x, y + dy, z);
            if (standable(level, feet)) {
                return Optional.of(feet);
            }
        }
        return Optional.empty();
    }

    static boolean standable(ServerLevel level, BlockPos feet) {
        var below = feet.below();
        boolean dry = level.getFluidState(feet).isEmpty() && level.getFluidState(below).isEmpty();
        boolean room = level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
        var ground = level.getBlockState(below);
        return dry && room && ground.isFaceSturdy(level, below, Direction.UP) && !ground.is(net.minecraft.world.level.block.Blocks.BARRIER);
    }

    /** The surface at column ({@code x}, {@code z}): the top block (not leaves), if its chunk is loaded. */
    static Optional<BlockPos> surface(ServerLevel level, int x, int z) {
        var column = new BlockPos(x, 0, z);
        return level.isLoaded(column) ? Optional.of(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below())
                : Optional.empty();
    }

    /**
     * A spot {@link #NEAR}-{@link #FAR} blocks behind {@code player}, where they are not looking: straight
     * behind first, then turning to either side up to their flanks.
     */
    static Optional<BlockPos> behind(ServerPlayer player) {
        var level = player.level();
        var look = player.getLookAngle();
        var back = new Vec3(-look.x, 0, -look.z);
        back = back.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : back.normalize();
        for (int distance = NEAR; distance <= FAR; distance += 4) {
            for (int turn : TURNS) {
                var way = back.yRot((float) Math.toRadians(turn));
                var spot = stand(level, (int) Math.floor(player.getX() + way.x * distance), player.getBlockY(),
                        (int) Math.floor(player.getZ() + way.z * distance));
                if (spot.isPresent()) {
                    return spot;
                }
            }
        }
        return Optional.empty();
    }

    /** A spot to stand on a step or two from {@code center}; {@code center} itself if none. */
    static BlockPos beside(ServerLevel level, BlockPos center, int index) {
        for (int ring = 1; ring <= 3; ring++) {
            for (int i = 0; i < 8; i++) {
                int turn = (i + index) % 8;
                int dx = (int) Math.round(Math.cos(Math.PI / 4 * turn) * ring);
                int dz = (int) Math.round(Math.sin(Math.PI / 4 * turn) * ring);
                var spot = stand(level, center.getX() + dx, center.getY(), center.getZ() + dz)
                        .filter(found -> Math.abs(found.getY() - center.getY()) <= 3);
                if (spot.isPresent()) {
                    return spot.get();
                }
            }
        }
        return center;
    }
}
