package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.tavern.Visitor;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The travellers the data packs give («taberna viva», {@link VisitorFiles}), loaded on server start
 * and on {@code /reload}: parsed off-thread, swapped on the server thread.
 */
public final class Visitors extends SimplePreparableReloadListener<Map<ResourceId, Visitor>> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "visitors");

    private volatile Map<ResourceId, Visitor> loaded = Map.of();

    public Map<ResourceId, Visitor> all() {
        return loaded;
    }

    public Optional<Visitor> get(ResourceId id) {
        return Optional.ofNullable(loaded.get(id));
    }

    /** Puts these visitors in force (GameTests, and the reload). */
    public void use(Map<ResourceId, Visitor> visitors) {
        loaded = Map.copyOf(visitors);
    }

    @Override
    protected Map<ResourceId, Visitor> prepare(ResourceManager resources, ProfilerFiller profiler) {
        return VisitorFiles.load(resources, problem -> CityMustGrow.LOG.warn("{}", problem));
    }

    @Override
    protected void apply(Map<ResourceId, Visitor> visitors, ResourceManager resources, ProfilerFiller profiler) {
        use(visitors);
        CityMustGrow.LOG.info("City Must Grow tavern visitors loaded: {}", visitors.keySet());
    }
}
