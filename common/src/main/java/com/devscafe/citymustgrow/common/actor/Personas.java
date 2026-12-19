package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.troop.TroopTree;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** The personas loaded from data packs, troops among them, and the troop tree; replaced as a whole on every (re)load. */
public final class Personas {

    private volatile Map<ResourceId, Persona> personas = Map.of();
    private volatile TroopTree tree = TroopTree.EMPTY;

    public Optional<Persona> get(ResourceId id) {
        return Optional.ofNullable(personas.get(id));
    }

    public Set<ResourceId> ids() {
        return personas.keySet();
    }

    /** The cultures and their troop trees (decision arvores-de-tropas); empty if a data pack has none. */
    public TroopTree tree() {
        return tree;
    }

    public void update(Map<ResourceId, Persona> loaded) {
        update(loaded, TroopTree.EMPTY);
    }

    public void update(Map<ResourceId, Persona> loaded, TroopTree troops) {
        personas = Map.copyOf(loaded);
        tree = troops;
    }
}
