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

    public List<Lot> lots() {
        return List.copyOf(lots);
    }

    void restore(List<Lot> saved) {
        lots.clear();
        saved.forEach(this::add);
    }
}
