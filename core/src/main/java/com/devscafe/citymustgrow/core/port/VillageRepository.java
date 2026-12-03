package com.devscafe.citymustgrow.core.port;

import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Optional;

/**
 * Port: where villages live between ticks and across restarts.
 *
 * <p>Villages are mutable aggregates; after changing one, call {@link #save} so the adapter
 * can persist it (for SavedData that means marking it dirty).
 */
public interface VillageRepository {

    Optional<Village> find(VillageId id);

    /** Every village, sorted by {@link VillageId} so iteration is deterministic. */
    List<Village> all();

    void save(Village village);

    void remove(VillageId id);
}
