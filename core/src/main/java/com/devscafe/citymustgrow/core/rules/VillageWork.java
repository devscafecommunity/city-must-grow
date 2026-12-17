package com.devscafe.citymustgrow.core.rules;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.Arrays;
import java.util.Optional;

/**
 * A work a village does that is no building: lamps, footpaths, bridges, its main street, its
 * wall, more guards.
 * Like a building it answers a need ({@link Need.Answer#work}) and opens at a level; unlike one
 * it takes no lot and is never finished for good, so a village does it for as long as a need that
 * presses asks for it, alongside whatever it is building. What each looks like (a torch or a
 * lantern, a palisade or stone) follows the village's level.
 */
public enum VillageWork {

    /** The spotter marks dark spots, the builder lights them. */
    LAMPS("citymustgrow:lamps", VillageLevel.VILLAGE),
    /** Footpaths from each building to the square. */
    PATHS("citymustgrow:paths", VillageLevel.VILLAGE),
    /** The cartographer lays a deck where a footpath crosses water. */
    BRIDGES("citymustgrow:bridges", VillageLevel.VILLAGE),
    /** The cartographer paves the main street, from the square to the gates: gravel, then cobbles. */
    STREETS("citymustgrow:streets", VillageLevel.TOWN),
    /** The cartographer raises the wall round the village. */
    WALL("citymustgrow:wall", VillageLevel.TOWN),
    /** The village hires one more guard than its founding garrison. */
    GUARDS("citymustgrow:guards", VillageLevel.TOWN);

    private final ResourceId id;
    private final int level;

    VillageWork(String id, int level) {
        this.id = ResourceId.parse(id);
        this.level = level;
    }

    public ResourceId id() {
        return id;
    }

    /** The level a village must have reached to do it. */
    public int level() {
        return level;
    }

    public static Optional<VillageWork> of(ResourceId id) {
        return Arrays.stream(values()).filter(work -> work.id.equals(id)).findFirst();
    }
}
