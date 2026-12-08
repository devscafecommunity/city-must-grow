package com.devscafe.citymustgrow.core.village;

/**
 * Broad kind of terrain a village sits in. Drives naming and building style. Adapters map concrete
 * biomes to a landscape. A landscape without templates of its own builds those of its
 * {@link #kin()} (R2.13: badlands build like the desert, cherry groves like the plains), dressed
 * in its own style by data pack.
 */
public enum Landscape {
    PLAINS,
    FOREST,
    TAIGA,
    SNOWY,
    DESERT,
    SAVANNA,
    JUNGLE,
    SWAMP,
    MOUNTAIN,
    COAST,
    BADLANDS,
    CHERRY;

    /** The landscape whose buildings this one borrows when it has none of its own. */
    public Landscape kin() {
        return switch (this) {
            case BADLANDS -> DESERT;
            case CHERRY, JUNGLE, SWAMP, FOREST, MOUNTAIN, COAST -> PLAINS;
            default -> this;
        };
    }
}
