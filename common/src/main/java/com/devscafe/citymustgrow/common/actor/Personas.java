package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** The personas loaded from data packs; replaced as a whole on every (re)load. */
public final class Personas {

    private volatile Map<ResourceId, Persona> personas = Map.of();

    public Optional<Persona> get(ResourceId id) {
        return Optional.ofNullable(personas.get(id));
    }

    public Set<ResourceId> ids() {
        return personas.keySet();
    }

    public void update(Map<ResourceId, Persona> loaded) {
        personas = Map.copyOf(loaded);
    }
}
