package com.devscafe.citymustgrow.core.village;

import java.util.Objects;

/** Where a village is: its center (the meeting point) and the landscape around it. */
public record VillageSite(Position center, Landscape landscape) {

    public VillageSite {
        Objects.requireNonNull(center, "center");
        Objects.requireNonNull(landscape, "landscape");
    }

    public static VillageSite at(Position center, Landscape landscape) {
        return new VillageSite(center, landscape);
    }
}
