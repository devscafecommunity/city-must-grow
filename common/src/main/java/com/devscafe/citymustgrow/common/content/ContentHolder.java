package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.core.sim.StandardSystems;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;

/**
 * The currently loaded {@link WorldContent} and the simulator built from it. Replaced as a
 * whole on every data pack (re)load, so readers always see a consistent pair.
 */
public final class ContentHolder {

    private record Loaded(WorldContent content, VillageSimulator simulator) {
    }

    private final int maxCatchUpDays;
    private volatile Loaded loaded;

    public ContentHolder(WorldContent initial, int maxCatchUpDays) {
        this.maxCatchUpDays = maxCatchUpDays;
        update(initial);
    }

    public void update(WorldContent content) {
        var systems = StandardSystems.of(content.economy(), content.rules());
        loaded = new Loaded(content, new VillageSimulator(systems, maxCatchUpDays));
    }

    public WorldContent content() {
        return loaded.content();
    }

    public VillageSimulator simulator() {
        return loaded.simulator();
    }
}
