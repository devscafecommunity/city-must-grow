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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The village's rounds set on the ground: the perimeter round around its outer beds, workplaces
 * and lots ({@link Routes#perimeter}), and the inner round around its heart. Every point is moved
 * in towards the village until it stands on dry ground no cliff away, or dropped: a guard sent to a
 * point in a river or up a cliff gets stuck or drowns (second playtest).
 */
record GuardRoutes(long at, Position rally, List<Position> perimeter, List<Position> inner) {

    /** Beds and workplaces this far from the center outline the village. */
    private static final int OUTLINE_RADIUS = 48;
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

    static GuardRoutes of(ServerLevel level, Village village, Position rally, long now) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        var outline = new ArrayList<Position>();
        level.getPoiManager().findAll(type -> true, pos -> true, centerPos, OUTLINE_RADIUS, PoiManager.Occupancy.ANY)
                .map(SettlementScanner::position)
                .forEach(outline::add);
        village.plan().lots().forEach(lot -> outline.addAll(corners(lot)));
        // However small the village, the round goes at least this far out: around it, not through it.
        outline.addAll(Routes.ring(center, MIN_RADIUS, MIN_RADIUS_POINTS));
        var perimeter = onGround(level, Routes.perimeter(center, outline, MARGIN, SPACING), center);
        var inner = onGround(level, Routes.ring(rally, INNER_RADIUS, INNER_POINTS), rally);
        return new GuardRoutes(now, rally, perimeter, inner);
    }

    private static List<Position> corners(Lot lot) {
        var origin = lot.origin();
        return List.of(origin, new Position(lot.maxX(), origin.y(), origin.z()),
                new Position(origin.x(), origin.y(), lot.maxZ()), new Position(lot.maxX(), origin.y(), lot.maxZ()));
    }

    private static List<Position> onGround(ServerLevel level, List<Position> route, Position center) {
        return route.stream()
                .flatMap(point -> dryGround(level, point, center).stream())
                .distinct()
                .toList();
    }

    /** The point, or the first one on its way in to the center, standing on dry ground near the center's height. */
    static Optional<Position> dryGround(ServerLevel level, Position point, Position center) {
        double dx = center.x() - point.x();
        double dz = center.z() - point.z();
        double length = Math.max(1, Math.sqrt(dx * dx + dz * dz));
        return Stream.iterate(0, shift -> shift <= Math.min(MAX_SHIFT, length), shift -> shift + 1)
                .map(shift -> new BlockPos((int) Math.round(point.x() + dx * shift / length), center.y(),
                        (int) Math.round(point.z() + dz * shift / length)))
                .filter(column -> level.isLoaded(column))
                .map(column -> column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(),
                        column.getZ())))
                .filter(stand -> Math.abs(stand.getY() - center.y()) <= MAX_CLIMB
                        && level.getFluidState(stand).isEmpty() && level.getFluidState(stand.below()).isEmpty())
                .findFirst()
                .map(SettlementScanner::position);
    }
}
