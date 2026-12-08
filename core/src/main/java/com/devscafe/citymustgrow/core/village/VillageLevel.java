package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;

/**
 * How far along a village is. Its level is kept on the village and only rises: what a level
 * unlocked (buildings, a better wall, brighter lamps, more workers of each trade) is never lost,
 * even if the village later loses people. What it takes to reach each level comes from the data
 * pack ({@code citymustgrow/level/<n>.json}); these are the levels the mod ships:
 * <ol>
 *   <li>a hamlet: a bell and a few beds, saving for its town hall;</li>
 *   <li>a village: its town hall stands;</li>
 *   <li>a town: people, a storehouse and farms enough to feed them;</li>
 *   <li>a walled town: a market, a well, guards and a closed palisade;</li>
 *   <li>a city;</li>
 *   <li>a capital.</li>
 * </ol>
 */
public final class VillageLevel {

    public static final ResourceId TOWN_HALL = ResourceId.parse("citymustgrow:town_hall");
    public static final int HAMLET = 1;
    public static final int VILLAGE = 2;
    public static final int TOWN = 3;
    public static final int WALLED_TOWN = 4;
    public static final int CITY = 5;
    public static final int CAPITAL = 6;

    private VillageLevel() {
    }

    public static int of(Village village) {
        return village.level();
    }

    /** Whether the town hall stands (not only planned or under way). */
    public static boolean hasTownHall(Village village) {
        return village.standing(TOWN_HALL) > 0;
    }
}
