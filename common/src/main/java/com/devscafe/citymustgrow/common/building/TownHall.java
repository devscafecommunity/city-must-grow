package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Optional;

/** The village's heart ({@code citymustgrow:town_hall}): where everyone gathers once it is built. */
public final class TownHall {

    public static final ResourceId ID = ResourceId.parse("citymustgrow:town_hall");

    private TownHall() {
    }

    /** The town hall's lot, once built (not while under construction). */
    public static Optional<Lot> built(Village village) {
        var underway = village.construction().map(Construction::lot);
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(ID))
                .filter(lot -> underway.map(building -> !building.equals(lot)).orElse(true))
                .findFirst();
    }

    /** The middle of the built town hall, a block above its ground. */
    public static Optional<Position> middle(Village village) {
        return built(village).map(lot -> new Position(lot.origin().x() + lot.width() / 2, lot.origin().y() + 1,
                lot.origin().z() + lot.depth() / 2));
    }
}
