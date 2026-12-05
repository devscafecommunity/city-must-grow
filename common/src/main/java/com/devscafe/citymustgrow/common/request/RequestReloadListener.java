package com.devscafe.citymustgrow.common.request;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.request.RequestRules;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/** Loads the villagers' requests on server start and on {@code /reload}: parsed off-thread, swapped on the server thread. */
public final class RequestReloadListener extends SimplePreparableReloadListener<RequestRules> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "requests");

    private final RequestTable table;

    public RequestReloadListener(RequestTable table) {
        this.table = table;
    }

    @Override
    protected RequestRules prepare(ResourceManager resources, ProfilerFiller profiler) {
        return RequestFiles.load(resources, problem -> CityMustGrow.LOG.error("{}", problem));
    }

    @Override
    protected void apply(RequestRules loaded, ResourceManager resources, ProfilerFiller profiler) {
        table.update(loaded);
        CityMustGrow.LOG.info("City Must Grow requests loaded: {} professions, {} rare enchantments",
                loaded.professions().size(), loaded.rare().size());
    }
}
