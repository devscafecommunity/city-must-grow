package com.devscafe.citymustgrow.core.cartography;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Optional;

/**
 * The building the governor wants next: the village tries it before anything its needs ask for.
 *
 * @param building the kind of building
 * @param spot     where the governor pointed on the map: the lot goes as near it as the ground allows
 * @param lot      for an improvement, the lot (its origin) of the building to improve
 */
public record Pin(ResourceId building, Optional<Position> spot, Optional<Position> lot) {

    public Pin {
        if (building == null) {
            throw new IllegalArgumentException("a pin needs a building");
        }
        spot = spot == null ? Optional.empty() : spot;
        lot = lot == null ? Optional.empty() : lot;
    }

    /** The building, wherever the village sites it. */
    public static Pin of(ResourceId building) {
        return new Pin(building, Optional.empty(), Optional.empty());
    }
}
