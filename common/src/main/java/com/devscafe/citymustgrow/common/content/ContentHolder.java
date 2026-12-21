package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.core.craft.CraftingContext;
import com.devscafe.citymustgrow.core.sim.StandardSystems;
import com.devscafe.citymustgrow.core.sim.Tuning;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;

/**
 * The currently loaded {@link WorldContent} and the simulator built from it. Replaced as a
 * whole on every data pack (re)load, so readers always see a consistent pair.
 */
public final class ContentHolder {

    private record Loaded(WorldContent content, VillageSimulator simulator) {
    }

    private final int maxCatchUpDays;
    /** How the server tunes the villages' days (its config, which reloads). */
    private final Tuning tuning;
    /** What crafting is told about the world: workers' levels and what villages keep back (R1.33, R1.34). */
    private final CraftingContext crafting = new CraftingContext();
    private volatile Loaded loaded;

    public ContentHolder(WorldContent initial, int maxCatchUpDays) {
        this(initial, maxCatchUpDays, Tuning.DEFAULT);
    }

    public ContentHolder(WorldContent initial, int maxCatchUpDays, Tuning tuning) {
        this.maxCatchUpDays = maxCatchUpDays;
        this.tuning = tuning;
        update(initial);
    }

    public void update(WorldContent content) {
        var systems = new java.util.ArrayList<>(StandardSystems.of(content.economy(), content.rules(), content.crafts(), crafting, tuning));
        systems.addAll(also);
        loaded = new Loaded(content, new VillageSimulator(systems, maxCatchUpDays));
    }

    /** Daily systems of the mod's other parts, run after the standard ones (the trades' goods, decision comercios). */
    private final java.util.List<com.devscafe.citymustgrow.core.sim.SimulationSystem> also = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Runs {@code system} every day too, after the standard ones; the simulator is rebuilt at once. */
    public ContentHolder also(com.devscafe.citymustgrow.core.sim.SimulationSystem system) {
        also.add(system);
        update(loaded.content());
        return this;
    }

    private java.util.function.Supplier<com.devscafe.citymustgrow.core.trade.Market> market = () -> null;

    /** The market whose prices decide what a village pays for a caravan's windfall (R1.30). */
    public ContentHolder buyingWith(java.util.function.Supplier<com.devscafe.citymustgrow.core.trade.Market> prices) {
        this.market = prices;
        return this;
    }

    public java.util.function.Supplier<com.devscafe.citymustgrow.core.trade.Market> market() {
        return market;
    }

    public CraftingContext crafting() {
        return crafting;
    }

    public WorldContent content() {
        return loaded.content();
    }

    public VillageSimulator simulator() {
        return loaded.simulator();
    }
}
