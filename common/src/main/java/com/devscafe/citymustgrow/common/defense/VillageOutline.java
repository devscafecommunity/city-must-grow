package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * What outlines a village on the ground: its beds, workplaces and bell (every point of interest
 * near the center), its lots and, for a village the world generated, every piece of it (houses,
 * streets, farms: RP.4, the outline used to miss the houses with no bed or workplace near the
 * bell). Lots and pieces count by their whole edge, so the wall keeps its margin from every side
 * of every building and never runs across one (RP.8). The guards' rounds go round it, and the wall
 * a margin further out.
 */
public final class VillageOutline {

    /** Points of interest this far from the center belong to the village. */
    public static final int RADIUS = 48;
    /** A building's edge is marked every this many blocks. */
    static final int EDGE_STEP = 3;
    /** A generated piece this far from the center is not part of this village (another, or a stray). */
    static final int PIECE_REACH = 160;

    private VillageOutline() {
    }

    public static List<Position> points(ServerLevel level, Village village) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        var outline = new ArrayList<Position>();
        outline.add(center);
        var pois = level.getPoiManager().findAll(type -> true, pos -> true, centerPos, RADIUS, PoiManager.Occupancy.ANY)
                .map(BlockPos::immutable)
                .toList();
        pois.stream().map(SettlementScanner::position).forEach(outline::add);
        village.plan().lots().forEach(lot -> outline.addAll(edge(lot.origin().x(), lot.origin().z(), lot.maxX(),
                lot.maxZ(), lot.origin().y())));
        generated(level, centerPos, pois)
                .filter(box -> Math.abs(box.getCenter().getX() - center.x()) <= PIECE_REACH
                        && Math.abs(box.getCenter().getZ() - center.z()) <= PIECE_REACH)
                .forEach(box -> outline.addAll(edge(box.minX(), box.minZ(), box.maxX(), box.maxZ(), box.minY())));
        return List.copyOf(outline);
    }

    /**
     * The pieces of the village the world generated here, if any: found from the bell or any of
     * the village's points of interest, as the bell may have moved into a hall the mod built.
     */
    static Stream<BoundingBox> generated(ServerLevel level, BlockPos center, List<BlockPos> pois) {
        return Stream.concat(Stream.of(center), pois.stream())
                .filter(level::isLoaded)
                .map(pos -> level.structureManager().getStructureWithPieceAt(pos, StructureTags.VILLAGE))
                .filter(StructureStart::isValid)
                .findFirst()
                .stream()
                .flatMap(start -> start.getPieces().stream())
                .map(piece -> piece.getBoundingBox());
    }

    /** Points along the edge of a rectangle, every {@link #EDGE_STEP} blocks, corners included. */
    private static List<Position> edge(int minX, int minZ, int maxX, int maxZ, int y) {
        var points = new ArrayList<Position>();
        for (int x = minX; x <= maxX; x += EDGE_STEP) {
            points.add(new Position(x, y, minZ));
            points.add(new Position(x, y, maxZ));
        }
        for (int z = minZ; z <= maxZ; z += EDGE_STEP) {
            points.add(new Position(minX, y, z));
            points.add(new Position(maxX, y, z));
        }
        points.add(new Position(maxX, y, minZ));
        points.add(new Position(minX, y, maxZ));
        points.add(new Position(maxX, y, maxZ));
        return points;
    }
}
