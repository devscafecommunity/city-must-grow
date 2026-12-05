package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/** Loads market prices on server start and on {@code /reload}: parsed off-thread, swapped on the server thread. */
public final class PriceReloadListener extends SimplePreparableReloadListener<PriceFiles.Catalogue> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "prices");

    private final MarketPrices prices;

    public PriceReloadListener(MarketPrices prices) {
        this.prices = prices;
    }

    @Override
    protected PriceFiles.Catalogue prepare(ResourceManager resources, ProfilerFiller profiler) {
        return PriceFiles.loadCatalogue(resources, problem -> CityMustGrow.LOG.error("{}", problem));
    }

    @Override
    protected void apply(PriceFiles.Catalogue loaded, ResourceManager resources, ProfilerFiller profiler) {
        prices.update(loaded);
        CityMustGrow.LOG.info("City Must Grow market prices loaded: {} goods", loaded.prices().goods().size());
    }
}
