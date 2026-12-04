package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Map;
import java.util.function.Consumer;

/** Use case: goods physically brought home by a worker enter the village's stock and ledger. */
public final class VillageDeliveries {

    private VillageDeliveries() {
    }

    public static Consumer<Map<ResourceId, Integer>> forJob(Village village, ResourceId job, VillageRepository repository) {
        return items -> {
            items.forEach(village.stockpile()::deposit);
            village.workLedger().recordDelivery(job, items.values().stream().mapToLong(Integer::longValue).sum());
            repository.save(village);
        };
    }
}
