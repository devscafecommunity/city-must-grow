package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;

/**
 * How far along a village is. Its level is kept on the village. It rises as the village earns
 * it and, when villages decline ({@link Decline}), falls one at a time after many days short of
 * what it asks. What the village already raised keeps the style of the highest level it reached
 * ({@link #peak}): a fallen city does not rebuild its brick wall in stone. What it takes to reach
 * each level comes from the data pack ({@code citymustgrow/level/<n>.json}); these are the levels
 * the mod ships:
 * <ol>
 *   <li>a hamlet: a bell and a few beds, saving for its town hall;</li>
 *   <li>a village: its town hall stands;</li>
 *   <li>a town: people, a storehouse and farms enough to feed them;</li>
 *   <li>a walled town: a market, a well, guards and a closed palisade;</li>
 *   <li>a city;</li>
 *   <li>a capital.</li>
 * </ol>
 *
 * <p>The town hall grows with the village, a grade at a time where it stands: a hall, then a manor
 * ({@link #MANOR}), then a castle ({@link #CASTLE}). Each grade is a building of its own, the one
 * improved into the next ({@code upgrades_to}), and each is the town hall ({@link #SEATS}): what
 * asks whether the village has its town hall, or counts it, counts any of them.
 */
public final class VillageLevel {

    public static final ResourceId TOWN_HALL = ResourceId.parse("citymustgrow:town_hall");
    /** The town hall of grade 2, a fortified manor. */
    public static final ResourceId MANOR = ResourceId.parse("citymustgrow:manor");
    /** The town hall of grade 3, a castle. */
    public static final ResourceId CASTLE = ResourceId.parse("citymustgrow:castle");
    /** The town hall at each of its grades, the first first. */
    public static final List<ResourceId> SEATS = List.of(TOWN_HALL, MANOR, CASTLE);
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

    /**
     * The highest level the village ever reached: the style its works keep (its wall, its paving),
     * so a village that fell keeps them as they were raised.
     */
    public static int peak(Village village) {
        return village.peakLevel();
    }

    /** Whether the town hall stands (not only planned or under way). */
    public static boolean hasTownHall(Village village) {
        return townHalls(village) > 0;
    }

    /** Whether {@code building} is the town hall, at any of its grades. */
    public static boolean isTownHall(ResourceId building) {
        return SEATS.contains(building);
    }

    /**
     * Town halls that stand, of any grade. One being improved into its next grade still counts:
     * the village keeps its town hall while the manor or the castle goes up where it stood, as it
     * keeps the beds of a house being improved.
     */
    public static int townHalls(Village village) {
        int standing = SEATS.stream().mapToInt(village::standing).sum();
        boolean improving = village.construction()
                .flatMap(Construction::replaces)
                .filter(old -> isTownHall(old.lot().building()))
                .isPresent();
        return standing + (improving ? 1 : 0);
    }

    /** Lots of town halls of any grade, the one going up too: what the village has decided to have. */
    public static long townHallLots(Village village) {
        return village.plan().lots().stream().filter(lot -> isTownHall(lot.building())).count();
    }
}
