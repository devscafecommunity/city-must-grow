package com.devscafe.citymustgrow.common.world;

import com.devscafe.citymustgrow.common.defense.VillageOutline;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Each village's {@link Land} in the world: round what outlines it ({@link VillageOutline}: its
 * lots and, for a village the world generated, its houses and streets), clear of the other
 * villages. Drawn again when the village's lots change (it built, a plot was set aside, the player
 * marked a spot for the wall) and now and then besides.
 */
public final class VillageLands {

    /** A land is drawn again this often even if the village's lots did not change. */
    static final long DRAW_EVERY = 1_200;

    private record Drawn(Land land, long at, List<Lot> lots) {
    }

    private final ServerLevel level;
    private final VillageRepository villages;
    private final Map<VillageId, Drawn> drawn = new HashMap<>();

    public VillageLands(ServerLevel level, VillageRepository villages) {
        this.level = level;
        this.villages = villages;
    }

    /** The land the village may build on. */
    public Land of(Village village) {
        long now = level.getGameTime();
        var lots = village.plan().lots();
        var last = drawn.get(village.id());
        if (last != null && now >= last.at() && now - last.at() < DRAW_EVERY && last.lots().equals(lots)
                && last.land().center().equals(village.site().center())) {
            return last.land();
        }
        var neighbours = villages.all().stream()
                .filter(other -> !other.id().equals(village.id()))
                .map(other -> other.site().center())
                .toList();
        var land = Land.of(village.site().center(), VillageOutline.points(level, village), neighbours);
        drawn.put(village.id(), new Drawn(land, now, List.copyOf(lots)));
        return land;
    }

    /** The village whose land {@code pos} is on (the one with the nearest center, if several). */
    public Optional<Village> at(BlockPos pos) {
        var here = SettlementScanner.position(pos);
        long reach = (long) Land.MAX_REACH * Land.MAX_REACH;
        return villages.all().stream()
                .filter(village -> village.site().center().horizontalDistanceSquared(here) <= reach)
                .filter(village -> of(village).contains(pos.getX(), pos.getZ()))
                .min(java.util.Comparator.comparingLong(
                        (Village village) -> village.site().center().horizontalDistanceSquared(here))
                        .thenComparing(Village::id));
    }
}
