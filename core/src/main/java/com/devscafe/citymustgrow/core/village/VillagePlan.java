package com.devscafe.citymustgrow.core.village;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** The village's urban plan: the lots it has reserved, in the order they were planned. */
public final class VillagePlan {

    private final List<Lot> lots = new ArrayList<>();

    public void add(Lot lot) {
        Objects.requireNonNull(lot, "lot");
        if (lots.stream().anyMatch(existing -> existing.overlaps(lot, 0))) {
            throw new IllegalArgumentException("lot overlaps an existing one: " + lot);
        }
        lots.add(lot);
    }

    /** Gives the land back (a plot taken over by its building). */
    public void remove(Lot lot) {
        lots.remove(lot);
    }

    /**
     * {@code fresh} takes the place of {@code old} (a building improved where it stands, on its lot
     * or on a wider one), keeping its turn among the lots: the village's oldest stay its oldest.
     */
    public void replace(Lot old, Lot fresh) {
        Objects.requireNonNull(fresh, "fresh");
        int at = lots.indexOf(old);
        if (at < 0) {
            throw new IllegalArgumentException("no such lot: " + old);
        }
        if (lots.stream().anyMatch(existing -> !existing.equals(old) && existing.overlaps(fresh, 0))) {
            throw new IllegalArgumentException("lot overlaps an existing one: " + fresh);
        }
        lots.set(at, fresh);
    }

    public List<Lot> lots() {
        return List.copyOf(lots);
    }

    void restore(List<Lot> saved) {
        lots.clear();
        saved.forEach(this::add);
    }
}
