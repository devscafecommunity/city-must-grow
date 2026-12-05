package com.devscafe.citymustgrow.common.world;

import com.devscafe.citymustgrow.common.defense.ThreatFilter;
import com.devscafe.citymustgrow.core.app.Settlement;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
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

    /** Beds (home POIs) within {@link #HOME_RADIUS} of {@code center}. */
    public static int homesAround(ServerLevel level, BlockPos center) {
        return (int) level.getPoiManager().getCountInRange(
                type -> type.is(PoiTypes.HOME), center, HOME_RADIUS, PoiManager.Occupancy.ANY);
    }

    private static Settlement settlementAt(ServerLevel level, PoiManager pois, BlockPos bell) {
        int homes = homesAround(level, bell);
        var villagers = level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(HOME_RADIUS));
        // R0.4: villagers penned in cells (trading halls, farms) do not make a village.
        int free = (int) villagers.stream().filter(villager -> !ThreatFilter.sealedIn(villager)).count();
        return new Settlement(position(bell), homes, villagers.size(), free,
                LandscapeClassifier.classify(level.getBiome(bell)));
    }

    public static Position position(BlockPos pos) {
        return new Position(pos.getX(), pos.getY(), pos.getZ());
    }
}
