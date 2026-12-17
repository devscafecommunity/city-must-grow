package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.Routes;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The village's rounds set on the ground: the perimeter round around its outer beds, workplaces
 * and lots ({@link Routes#perimeter}), and the inner round around its heart. Every point is moved
 * in towards the village until it stands on dry ground no cliff away, or dropped: a guard sent to a
 * point in a river or up a cliff gets stuck or drowns (second playtest). So is a point on top of
 * something (a tree, a roof, a fence, the village's own wall) or inside one of its lots: the map
 * of heights says where the highest block is, not where someone can walk (sixth playtest). What
 * still cannot be walked to, the guards find out on their way and leave out ({@code Rounds}).
 */
record GuardRoutes(long at, Position rally, List<Position> perimeter, List<Position> inner) {

    /** The perimeter is never closer to the center than this (plus the margin). */
    private static final int MIN_RADIUS = 16;
    private static final int MIN_RADIUS_POINTS = 8;
    /** The perimeter passes this far outside the outer buildings. */
    private static final int MARGIN = 4;
    private static final int SPACING = 8;
    private static final int INNER_RADIUS = 10;
    private static final int INNER_POINTS = 6;
    /** How far in a point may be moved looking for dry ground. */
    private static final int MAX_SHIFT = 12;
    /** Ground more than this above or below the center is a cliff or a pit, not the village. */
    private static final int MAX_CLIMB = 10;
    /** A point more than this above the ground {@link #AROUND} blocks from it is on top of something. */
    private static final int MAX_STEP = 2;
    private static final int AROUND = 2;

    static GuardRoutes of(ServerLevel level, Village village, Position rally, long now) {
        var center = village.site().center();
        var outline = new ArrayList<>(VillageOutline.points(level, village));
        // However small the village, the round goes at least this far out: around it, not through it.
        outline.addAll(Routes.ring(center, MIN_RADIUS, MIN_RADIUS_POINTS));
        var lots = village.plan().lots();
        var perimeter = onGround(level, Routes.perimeter(center, outline, MARGIN, SPACING), center, lots);
        var inner = onGround(level, Routes.ring(rally, INNER_RADIUS, INNER_POINTS), rally, lots);
        return new GuardRoutes(now, rally, perimeter, inner);
    }

    private static List<Position> onGround(ServerLevel level, List<Position> route, Position center, List<Lot> lots) {
        return route.stream()
                .flatMap(point -> dryGround(level, point, center, lots).stream())
                .distinct()
                .toList();
    }

    /** No lots to keep out of. */
    static Optional<Position> dryGround(ServerLevel level, Position point, Position center) {
        return dryGround(level, point, center, List.of());
    }

    /**
     * The point, or the first one on its way in to the center, standing on dry, walkable ground near
     * the center's height, outside the village's lots.
     */
    static Optional<Position> dryGround(ServerLevel level, Position point, Position center, List<Lot> lots) {
        double dx = center.x() - point.x();
        double dz = center.z() - point.z();
        double length = Math.max(1, Math.sqrt(dx * dx + dz * dz));
        return Stream.iterate(0, shift -> shift <= Math.min(MAX_SHIFT, length), shift -> shift + 1)
                .map(shift -> new BlockPos((int) Math.round(point.x() + dx * shift / length), center.y(),
                        (int) Math.round(point.z() + dz * shift / length)))
                .filter(column -> level.isLoaded(column))
                .filter(column -> lots.stream().noneMatch(lot -> lot.origin().x() <= column.getX()
                        && column.getX() <= lot.maxX() && lot.origin().z() <= column.getZ() && column.getZ() <= lot.maxZ()))
                .map(column -> column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(),
                        column.getZ())))
                .filter(stand -> Math.abs(stand.getY() - center.y()) <= MAX_CLIMB
                        && level.getFluidState(stand).isEmpty() && level.getFluidState(stand.below()).isEmpty()
                        && walkable(level, stand))
                .findFirst()
                .map(SettlementScanner::position);
    }

    /**
     * Whether someone can walk to {@code stand} and stand there: on a block with a whole top that
     * is not a tree's trunk, and not perched on something (a roof, a pillar, a wall): the ground
     * {@link #AROUND} blocks away, on any side, is no more than {@link #MAX_STEP} lower.
     */
    private static boolean walkable(ServerLevel level, BlockPos stand) {
        var under = level.getBlockState(stand.below());
        if (!under.isFaceSturdy(level, stand.below(), Direction.UP) || under.is(BlockTags.LOGS)) {
            return false;
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            var beside = stand.relative(side, AROUND);
            if (level.isLoaded(beside) && stand.getY() - level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    beside.getX(), beside.getZ()) > MAX_STEP) {
                return false;
            }
        }
        return true;
    }
}
