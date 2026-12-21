package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.tavern.Companion;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The companions the data packs give (decision tavernas-e-mercenarios §5), loaded on server start
 * and on {@code /reload}: parsed off-thread, swapped on the server thread. One that follows a player
 * and is gone from the data packs after a reload still follows (their member keeps their troop).
 */
public final class Companions extends SimplePreparableReloadListener<Map<String, Companion>> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "companions");

    private volatile Map<String, Companion> loaded = Map.of();

    public Map<String, Companion> all() {
        return loaded;
    }

    public Optional<Companion> get(String id) {
        return Optional.ofNullable(loaded.get(id));
    }

    /** Puts these companions in force (GameTests, and the reload). */
    public void use(Map<String, Companion> companions) {
        loaded = Map.copyOf(companions);
    }

    @Override
    protected Map<String, Companion> prepare(ResourceManager resources, ProfilerFiller profiler) {
        return CompanionFiles.load(resources, problem -> CityMustGrow.LOG.warn("{}", problem));
    }

    @Override
    protected void apply(Map<String, Companion> companions, ResourceManager resources, ProfilerFiller profiler) {
        use(companions);
        CityMustGrow.LOG.info("City Must Grow companions loaded: {}", companions.keySet());
    }
}
