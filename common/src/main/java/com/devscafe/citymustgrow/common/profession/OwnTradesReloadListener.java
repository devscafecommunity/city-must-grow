package com.devscafe.citymustgrow.common.profession;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads the trades' offers ({@link OwnTrades}) on server start and on {@code /reload}: parsed
 * off-thread, swapped on the server thread. Offers already given keep what they were.
 */
public final class OwnTradesReloadListener extends SimplePreparableReloadListener<Map<ResourceId, Map<Integer, List<OwnTrades.Offer>>>> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "offers");

    @Override
    protected Map<ResourceId, Map<Integer, List<OwnTrades.Offer>>> prepare(ResourceManager resources, ProfilerFiller profiler) {
        return OwnTrades.load(resources, problem -> CityMustGrow.LOG.warn("City Must Grow offers: {}", problem));
    }

    @Override
    protected void apply(Map<ResourceId, Map<Integer, List<OwnTrades.Offer>>> loaded, ResourceManager resources,
                         ProfilerFiller profiler) {
        OwnTrades.use(loaded);
        CityMustGrow.LOG.info("City Must Grow offers loaded for {}", loaded.keySet());
    }
}
