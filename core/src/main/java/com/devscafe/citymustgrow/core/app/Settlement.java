package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;

/**
 * What an adapter observed in the world: a meeting point (bell), the homes (beds) around it,
 * the villagers living there and how many of them are free to move (not penned in a cell).
 */
public record Settlement(Position meetingPoint, int homes, int residents, int freeResidents, Landscape landscape) {

    /** A settlement whose villagers are all free (what most observers and tests mean). */
    public Settlement(Position meetingPoint, int homes, int residents, Landscape landscape) {
        this(meetingPoint, homes, residents, residents, landscape);
    }
}
