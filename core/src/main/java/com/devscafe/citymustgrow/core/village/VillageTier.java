package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;

/**
 * How far along a village is, for what grows with it (prettier lamps, more workers of each kind):
 * <ol>
 *   <li>a hamlet, without its town hall yet;</li>
 *   <li>a village with its town hall;</li>
 *   <li>a town: its hall and {@link #TOWN_POPULATION} people;</li>
 *   <li>a city: {@link #CITY_POPULATION} people.</li>
 * </ol>
 */
public final class VillageTier {

    public static final ResourceId TOWN_HALL = ResourceId.parse("citymustgrow:town_hall");
    public static final int HAMLET = 1;
    public static final int VILLAGE = 2;
    public static final int TOWN = 3;
    public static final int CITY = 4;
    public static final int TOWN_POPULATION = 20;
    public static final int CITY_POPULATION = 40;

    private VillageTier() {
    }

    public static int of(Village village) {
        if (!hasTownHall(village)) {
            return HAMLET;
        }
        if (village.population() >= CITY_POPULATION) {
            return CITY;
        }
        return village.population() >= TOWN_POPULATION ? TOWN : VILLAGE;
    }

    /** Whether the town hall stands (not only planned or under way). */
    public static boolean hasTownHall(Village village) {
        var underway = village.construction().map(Construction::lot);
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(TOWN_HALL))
                .anyMatch(lot -> underway.filter(lot::equals).isEmpty());
    }
}
