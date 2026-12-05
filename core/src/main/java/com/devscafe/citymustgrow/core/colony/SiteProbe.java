package com.devscafe.citymustgrow.core.colony;

import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;

/**
 * Port (R2.25): what the world generator says about land nobody has loaded. Asking never loads or
 * generates a chunk. Tests use a fake.
 */
public interface SiteProbe {

    /** Surface of one column. */
    record Column(int height, Landscape landscape, boolean ocean, boolean river, boolean peak) {
    }

    /** What lies within a radius of a column. */
    record Nearby(boolean water, boolean wood, boolean stone, boolean farmable) {

        public static final Nearby EVERYTHING = new Nearby(true, true, true, true);
    }

    Column column(int x, int z);

    Nearby nearby(int x, int z, int radius);

    /** A vanilla structure (a village, a pillager outpost...) that would be built over. */
    boolean structureNear(int x, int z);

    /**
     * Vanilla villages that may exist within {@code radius} of {@code center}, known only by the
     * math of where they could be, never visited (R2.18). Empty if the adapter cannot tell.
     */
    default List<Position> vanillaVillagesWithin(Position center, int radius) {
        return List.of();
    }
}
