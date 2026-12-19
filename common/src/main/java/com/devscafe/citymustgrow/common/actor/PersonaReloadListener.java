package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads personas on server start and on {@code /reload}: parsed off-thread, swapped on the server
 * thread. Actors already in the world keep what their persona gave them until it is applied again.
 */
public final class PersonaReloadListener extends SimplePreparableReloadListener<PersonaFiles.Loaded> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "personas");

    private final Personas personas;

    public PersonaReloadListener(Personas personas) {
        this.personas = personas;
    }

    @Override
    protected PersonaFiles.Loaded prepare(ResourceManager resources, ProfilerFiller profiler) {
        return PersonaFiles.loadAll(resources);
    }

    @Override
    protected void apply(PersonaFiles.Loaded loaded, ResourceManager resources, ProfilerFiller profiler) {
        personas.update(loaded.personas(), loaded.tree());
        CityMustGrow.LOG.info("City Must Grow personas loaded: {} ({} troops of {} cultures)",
                loaded.personas().keySet().stream().filter(id -> !id.path().startsWith(PersonaFiles.TROOP_PREFIX)).toList(),
                loaded.tree().troops().size(), loaded.tree().cultures().size());
    }
}
