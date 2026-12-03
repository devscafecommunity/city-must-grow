package com.devscafe.citymustgrow.core.port;

import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

/** Fake repository for application-layer tests. */
public final class InMemoryVillageRepository implements VillageRepository {

    private final TreeMap<VillageId, Village> villages = new TreeMap<>();

    @Override
    public Optional<Village> find(VillageId id) {
        return Optional.ofNullable(villages.get(id));
    }

    @Override
    public List<Village> all() {
        return List.copyOf(villages.values());
    }

    @Override
    public void save(Village village) {
        villages.put(village.id(), village);
    }

    @Override
    public void remove(VillageId id) {
        villages.remove(id);
    }
}
