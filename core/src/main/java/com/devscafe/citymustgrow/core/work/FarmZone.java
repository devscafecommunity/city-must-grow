package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * Where a village's farmers may harvest: the footprint of its farm lots (with a one block margin)
 * and a radius around its center. Crops anywhere else belong to someone else (a player's farm
 * out in the countryside) and are left alone.
 */
public final class FarmZone {

    public static final ResourceId FARM = ResourceId.of(CityMustGrowApi.MOD_ID, "farm");
    /** Blocks around the village center that count as the village's own fields. */
    public static final int CENTER_RADIUS = 20;
    private static final int MARGIN = 1;

    private FarmZone() {
    }

    public static boolean contains(Village village, Position crop) {
        var center = village.site().center();
        long dx = crop.x() - center.x();
        long dz = crop.z() - center.z();
        if (dx * dx + dz * dz <= (long) CENTER_RADIUS * CENTER_RADIUS) {
            return true;
        }
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(FARM))
                .anyMatch(lot -> crop.x() >= lot.origin().x() - MARGIN && crop.x() <= lot.maxX() + MARGIN
                        && crop.z() >= lot.origin().z() - MARGIN && crop.z() <= lot.maxZ() + MARGIN);
    }
}
