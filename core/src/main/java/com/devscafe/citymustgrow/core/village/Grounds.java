package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The ground a building keeps around its lot to grow on (docs/decisions/integracao-dos-geradores.md,
 * step 2b): the town hall is raised a hall in the middle of a plot as large as the castle it may
 * one day be, and the rest of that plot stays the village's, free of other buildings, until the
 * hall grows over it.
 *
 * <p>Lots never overlap, so the grounds are kept as up to four plots ({@link Plots#isPlot}) round
 * the building's lot: a strip before it and one behind it as wide as the grounds, one on each side
 * as deep as the lot. They are recorded under {@link #of(ResourceId)} the building's kind, so they
 * are never taken for the plot of a building still to come, and like every plot they keep other
 * buildings off the land and are not counted as a building.
 */
public final class Grounds {

    private static final String PREFIX = "grounds/";

    private Grounds() {
    }

    /** The id the grounds of a building of kind {@code building} are recorded under: a plot. */
    public static ResourceId of(ResourceId building) {
        return Plots.of(ResourceId.of(building.namespace(), PREFIX + building.path()));
    }

    /**
     * Sets {@code area} aside round the building on {@code lot} as its grounds, in place of any it
     * had. Nothing is set aside where {@code area} does not hold the lot whole. The area must not
     * overlap any lot of the plan but the building's own and its old grounds.
     */
    public static void setAside(VillagePlan plan, Lot lot, Lot area) {
        release(plan, lot);
        if (!holds(area, lot)) {
            return;
        }
        strips(lot, area).forEach(plan::add);
    }

    /**
     * The box the building on {@code lot} and its grounds cover; empty if it has none.
     */
    public static Optional<Lot> area(VillagePlan plan, Lot lot) {
        var strips = stripsOf(plan, lot);
        if (strips.isEmpty()) {
            return Optional.empty();
        }
        int x0 = lot.origin().x();
        int z0 = lot.origin().z();
        int x1 = lot.maxX();
        int z1 = lot.maxZ();
        for (var strip : strips) {
            x0 = Math.min(x0, strip.origin().x());
            z0 = Math.min(z0, strip.origin().z());
            x1 = Math.max(x1, strip.maxX());
            z1 = Math.max(z1, strip.maxZ());
        }
        return Optional.of(new Lot(lot.building(), new Position(x0, lot.origin().y(), z0), x1 - x0 + 1, z1 - z0 + 1));
    }

    /** Gives the grounds of the building on {@code lot} back (they are no longer set aside); the box they covered with it. */
    public static Optional<Lot> release(VillagePlan plan, Lot lot) {
        var area = area(plan, lot);
        stripsOf(plan, lot).forEach(plan::remove);
        return area;
    }

    /** Whether {@code lot} is a strip of some building's grounds. */
    public static boolean isGrounds(Lot lot) {
        return Plots.isPlot(lot) && lot.building().path().startsWith("plot/" + PREFIX);
    }

    /** The strips of the building on {@code lot}: its grounds' plots that touch it. */
    private static List<Lot> stripsOf(VillagePlan plan, Lot lot) {
        var id = of(lot.building());
        return plan.lots().stream()
                .filter(other -> other.building().equals(id))
                .filter(other -> other.overlaps(lot, 1))
                .toList();
    }

    /** The plots of {@code area} round {@code lot}: before, behind, west, east; none that would be empty. */
    static List<Lot> strips(Lot lot, Lot area) {
        var id = of(lot.building());
        int y = lot.origin().y();
        var strips = new ArrayList<Lot>();
        int north = lot.origin().z() - area.origin().z();
        if (north > 0) {
            strips.add(new Lot(id, new Position(area.origin().x(), y, area.origin().z()), area.width(), north));
        }
        int south = area.maxZ() - lot.maxZ();
        if (south > 0) {
            strips.add(new Lot(id, new Position(area.origin().x(), y, lot.maxZ() + 1), area.width(), south));
        }
        int west = lot.origin().x() - area.origin().x();
        if (west > 0) {
            strips.add(new Lot(id, new Position(area.origin().x(), y, lot.origin().z()), west, lot.depth()));
        }
        int east = area.maxX() - lot.maxX();
        if (east > 0) {
            strips.add(new Lot(id, new Position(lot.maxX() + 1, y, lot.origin().z()), east, lot.depth()));
        }
        return List.copyOf(strips);
    }

    /** Whether {@code area} holds every column of {@code lot}. */
    public static boolean holds(Lot area, Lot lot) {
        return area.origin().x() <= lot.origin().x() && lot.maxX() <= area.maxX()
                && area.origin().z() <= lot.origin().z() && lot.maxZ() <= area.maxZ();
    }
}
