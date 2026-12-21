package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.app.GeneratedPlaces;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * The taverns standing in a level (decision tavernas-e-mercenarios §3): a village's built
 * {@code citymustgrow:tavern} lot, and the keeper's place behind its bar (the plan's
 * {@link Anchor.Kind#WORK_SPOT}, turned as it was built). A tavern raised from a template marks no
 * place: its keeper stands at the lot's middle.
 */
public final class TavernPlaces {

    public static final ResourceId TAVERN = ResourceId.parse("citymustgrow:tavern");

    /** A tavern: its village, its lot and where its keeper stands. */
    public record Tavern(Village village, Lot lot, BlockPos keeper) {

        public VillageId id() {
            return village.id();
        }
    }

    private TavernPlaces() {
    }

    /** Every standing tavern of the level, in its villages' order. */
    public static List<Tavern> of(ServerLevel level) {
        var villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
        var taverns = new ArrayList<Tavern>();
        for (var village : villages.all()) {
            village.plan().lots().stream()
                    .filter(lot -> lot.building().equals(TAVERN) && !village.isUnderway(lot))
                    .findFirst()
                    .ifPresent(lot -> taverns.add(new Tavern(village, lot, keeper(works, village, lot))));
        }
        return taverns;
    }

    /** The tavern of the village {@code id} in the level, if it has one standing. */
    public static Optional<Tavern> of(ServerLevel level, VillageId id) {
        return of(level).stream().filter(tavern -> tavern.id().equals(id)).findFirst();
    }

    private static BlockPos keeper(WorksSavedData works, Village village, Lot lot) {
        return works.of(village.id()).stream()
                .filter(work -> work.lot().equals(lot))
                .findFirst()
                .flatMap(work -> GeneratedPlaces.of(lot, work.blueprint(), work.rotation(), Anchor.Kind.WORK_SPOT).stream().findFirst())
                .map(place -> new BlockPos(place.at().x(), place.at().y(), place.at().z()))
                .orElseGet(() -> new BlockPos(lot.origin().x() + lot.width() / 2, lot.origin().y() + 1,
                        lot.origin().z() + lot.depth() / 2));
    }
}
