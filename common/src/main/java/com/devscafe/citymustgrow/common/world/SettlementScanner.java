package com.devscafe.citymustgrow.common.world;

import com.devscafe.citymustgrow.common.defense.ThreatFilter;
import com.devscafe.citymustgrow.core.app.Settlement;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.phys.AABB;

/**
 * Reads vanilla points of interest around given positions: every bell (meeting POI) is a
 * candidate settlement, measured by the beds (home POIs) and villagers around it. Only loaded POI sections
 * are visited, so scanning never loads chunks.
 */
public final class SettlementScanner {

    /** How far from each scan origin bells are looked for. */
    public static final int SCAN_RADIUS = 64;
    /** How far from a bell its homes are counted. */
    public static final int HOME_RADIUS = 48;
    /** Points of interest are found by their distance in space: a bed up a hill at the land's edge still counts. */
    private static final int VERTICAL_SLACK = 32;

    private SettlementScanner() {
    }

    public static List<Settlement> scan(ServerLevel level, Collection<BlockPos> origins) {
        PoiManager pois = level.getPoiManager();
        return origins.stream()
                .flatMap(origin -> pois.findAll(type -> type.is(PoiTypes.MEETING), pos -> true, origin, SCAN_RADIUS,
                        PoiManager.Occupancy.ANY))
                .map(BlockPos::immutable)
                .distinct()
                .map(bell -> settlementAt(level, pois, bell))
                .toList();
    }

    /**
     * Usable beds (home POIs) within {@link #HOME_RADIUS} of {@code center} (R2.10): a bed counts only
     * if a villager can get in it, with room above and a side to step in from. A bed boxed in by
     * blocks, or under a ceiling, is a POI on paper and would count as a free home forever.
     */
    public static int homesAround(ServerLevel level, BlockPos center) {
        return (int) level.getPoiManager().findAll(type -> type.is(PoiTypes.HOME), pos -> true, center, HOME_RADIUS,
                        PoiManager.Occupancy.ANY)
                .filter(bed -> usable(level, bed))
                .count();
    }

    /**
     * Usable beds on the village's {@code land}, as {@link #homesAround}: a village counts the homes
     * of all its land, not only those round its bell (third playtest: a house built past the old
     * circle would have been no home, and the village would have kept building them).
     */
    public static int homesOn(ServerLevel level, Land land) {
        var center = new BlockPos(land.center().x(), land.center().y(), land.center().z());
        return (int) level.getPoiManager().findAll(type -> type.is(PoiTypes.HOME),
                        bed -> land.contains(bed.getX(), bed.getZ()), center, land.radius() + VERTICAL_SLACK,
                        PoiManager.Occupancy.ANY)
                .filter(bed -> usable(level, bed))
                .count();
    }

    /** Room above the bed and at least one open side (not solid) to reach it from. */
    static boolean usable(ServerLevel level, BlockPos bed) {
        if (!level.isLoaded(bed) || !level.getBlockState(bed.above()).getCollisionShape(level, bed.above()).isEmpty()) {
            return false;
        }
        for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var beside = bed.relative(side);
            if (level.getBlockState(beside).getCollisionShape(level, beside).isEmpty()
                    || level.getBlockState(beside).getBlock() instanceof net.minecraft.world.level.block.BedBlock) {
                return true;
            }
        }
        return false;
    }

    private static Settlement settlementAt(ServerLevel level, PoiManager pois, BlockPos bell) {
        int homes = homesAround(level, bell);
        var villagers = Townsfolk.around(level, new AABB(bell).inflate(HOME_RADIUS));
        // R0.4: villagers penned in cells (trading halls, farms) do not make a village.
        int free = (int) villagers.stream().filter(villager -> !ThreatFilter.sealedIn(villager)).count();
        return new Settlement(position(bell), homes, villagers.size(), free,
                LandscapeClassifier.classify(level.getBiome(bell)));
    }

    public static Position position(BlockPos pos) {
        return new Position(pos.getX(), pos.getY(), pos.getZ());
    }
}
