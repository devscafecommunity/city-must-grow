package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Optional;

/**
 * Land set aside for a building the village has not started yet (the town hall's, by the bell, as
 * soon as a village is found). A plot is a lot under the building's id with {@code plot/} before
 * its path: it keeps other buildings off the land and is not counted as the building itself; the
 * building takes it over when it starts, if it fits.
 */
public final class Plots {

    private static final String PREFIX = "plot/";

    private Plots() {
    }

    /** The id plots for {@code building} are recorded under. */
    public static ResourceId of(ResourceId building) {
        return ResourceId.of(building.namespace(), PREFIX + building.path());
    }

    public static boolean isPlot(Lot lot) {
        return lot.building().path().startsWith(PREFIX);
    }

    /** The village's plot for {@code building}, if it set one aside. */
    public static Optional<Lot> plotFor(VillagePlan plan, ResourceId building) {
        var id = of(building);
        return plan.lots().stream().filter(lot -> lot.building().equals(id)).findFirst();
    }
}
