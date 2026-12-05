package com.devscafe.citymustgrow.core.colony;

import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.EnumSet;
import java.util.Set;

/**
 * What makes a site fit for a colony (R2.26); the hard rules, a candidate failing any is out.
 *
 * @param landscapes       landscapes a colony may be founded in
 * @param maxSlope         greatest height difference (blocks) between the center and any sample
 * @param flatTolerance    a sample this close to the center's height counts as flat
 * @param minFlatPercent   share of samples (0..100) that must be flat
 * @param sampleSpacing    blocks between the 5x5 samples
 * @param resourceRadius   water, wood, stone and farmable soil must be this near
 * @param minVillageDistance blocks from any known (or potential) village
 * @param routeStep        blocks between samples along the route from the origin
 * @param ravineDrop       a drop of this many blocks between route samples is a ravine
 */
public record SiteRules(Set<Landscape> landscapes, int maxSlope, int flatTolerance, int minFlatPercent,
                        int sampleSpacing, int resourceRadius, int minVillageDistance, int routeStep,
                        int ravineDrop) {

    public static final SiteRules DEFAULT = new SiteRules(
            EnumSet.of(Landscape.PLAINS, Landscape.FOREST, Landscape.TAIGA, Landscape.SAVANNA, Landscape.SNOWY),
            8, 2, 60, 4, 48, 96, 32, 16);

    public SiteRules {
        landscapes = landscapes.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(landscapes));
        if (maxSlope < 0 || flatTolerance < 0 || minFlatPercent < 0 || minFlatPercent > 100 || sampleSpacing < 1
                || resourceRadius < 0 || minVillageDistance < 0 || routeStep < 1 || ravineDrop < 1) {
            throw new IllegalArgumentException("bad site rules");
        }
    }
}
