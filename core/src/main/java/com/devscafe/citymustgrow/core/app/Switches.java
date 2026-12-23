package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.EnumSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * What the server's config switches off (R0.8): whole systems, whole dimensions, single villages.
 * Everything is on unless listed. A village's own switch turns off all its systems.
 */
public record Switches(Set<System> offSystems, Set<String> offDimensions, Set<VillageId> offVillages) {

    /** The systems that can be switched off. */
    public enum System { ECONOMY, CONSTRUCTION, DEFENSE, TRADE, NETWORK, COLONIZATION, QUESTS, PROGRESSION, TAVERNS, VISITORS, READING, ARMS, BANDITS, GOVERNANCE, COMMERCE, AVENUES, APPRENTICESHIPS }

    public static final Switches ALL_ON = new Switches(Set.of(), Set.of(), Set.of());

    public Switches {
        offSystems = offSystems.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(offSystems));
        offDimensions = Set.copyOf(new TreeSet<>(offDimensions));
        offVillages = Set.copyOf(offVillages);
    }

    /** These switches with {@code system} off everywhere. */
    public Switches without(System system) {
        var off = EnumSet.of(system);
        off.addAll(offSystems);
        return new Switches(off, offDimensions, offVillages);
    }

    /** Whether the dimension is on at all (villages are found and simulated in it). */
    public boolean dimensionEnabled(String dimension) {
        return !offDimensions.contains(dimension);
    }

    /** Whether the system runs in the dimension at all. */
    public boolean enabled(System system, String dimension) {
        return !offSystems.contains(system) && !offDimensions.contains(dimension);
    }

    /** Whether the system runs for this village in the dimension. */
    public boolean enabled(System system, String dimension, VillageId village) {
        return enabled(system, dimension) && !offVillages.contains(village);
    }
}
