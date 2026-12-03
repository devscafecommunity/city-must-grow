package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Optional;

/** Delegating repository that records which villages were saved. */
record RecordingRepository(VillageRepository delegate, List<VillageId> saved) implements VillageRepository {

    @Override
    public Optional<Village> find(VillageId id) {
        return delegate.find(id);
    }

    @Override
    public List<Village> all() {
        return delegate.all();
    }

    @Override
    public void save(Village village) {
        saved.add(village.id());
        delegate.save(village);
    }

    @Override
    public void remove(VillageId id) {
        delegate.remove(id);
    }
}
