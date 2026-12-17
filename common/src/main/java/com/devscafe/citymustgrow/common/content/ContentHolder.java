package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.core.craft.CraftingContext;
import com.devscafe.citymustgrow.core.sim.StandardSystems;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Decline;
import java.util.function.Supplier;

/**
 * The currently loaded {@link WorldContent} and the simulator built from it. Replaced as a
 * whole on every data pack (re)load, so readers always see a consistent pair.
 */
public final class ContentHolder {

    private record Loaded(WorldContent content, VillageSimulator simulator) {
    }

    private final int maxCatchUpDays;
    /** How villages decline, read each simulated day (the server config, which reloads). */
    private final Supplier<Decline> decline;
    /** What crafting is told about the world: workers' levels and what villages keep back (R1.33, R1.34). */
    private final CraftingContext crafting = new CraftingContext();
    private volatile Loaded loaded;

    public ContentHolder(WorldContent initial, int maxCatchUpDays) {
        this(initial, maxCatchUpDays, () -> Decline.DEFAULT);
    }

    public ContentHolder(WorldContent initial, int maxCatchUpDays, Supplier<Decline> decline) {
        this.maxCatchUpDays = maxCatchUpDays;
        this.decline = decline;
        update(initial);
    }

    public void update(WorldContent content) {
        var systems = StandardSystems.of(content.economy(), content.rules(), content.crafts(), crafting, decline);
        loaded = new Loaded(content, new VillageSimulator(systems, maxCatchUpDays));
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
