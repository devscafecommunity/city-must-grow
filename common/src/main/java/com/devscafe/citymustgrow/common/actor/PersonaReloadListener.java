package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads personas on server start and on {@code /reload}: parsed off-thread, swapped on the server
 * thread. Actors already in the world keep what their persona gave them until it is applied again.
 */
public final class PersonaReloadListener extends SimplePreparableReloadListener<Map<ResourceId, Persona>> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "personas");

    private final Personas personas;

    public PersonaReloadListener(Personas personas) {
        this.personas = personas;
    }

    @Override
    protected Map<ResourceId, Persona> prepare(ResourceManager resources, ProfilerFiller profiler) {
        return PersonaFiles.load(resources);
    }

    @Override
    protected void apply(Map<ResourceId, Persona> loaded, ResourceManager resources, ProfilerFiller profiler) {
        personas.update(loaded);
        CityMustGrow.LOG.info("City Must Grow personas loaded: {}", loaded.keySet());
    }
}
