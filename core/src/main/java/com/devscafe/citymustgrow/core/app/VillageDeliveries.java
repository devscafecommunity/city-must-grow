package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Recipe;
import com.devscafe.citymustgrow.core.kernel.Ordered;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Use case: goods physically brought home by a worker enter the village's stock and ledger.
 * Raw goods covered by the job's recipes (wheat) are processed at once (bread); the ledger
 * counts finished goods only, so raw leftovers never count as a day's work twice.
 */
public final class VillageDeliveries {

    private VillageDeliveries() {
    }

    public static Consumer<Map<ResourceId, Integer>> forJob(Village village, ResourceId job, VillageRepository repository) {
        return forJob(village, job, repository, List.of());
    }

    public static Consumer<Map<ResourceId, Integer>> forJob(Village village, ResourceId job, VillageRepository repository,
                                                            List<Recipe> recipes) {
        Set<ResourceId> rawGoods = recipes.stream().map(Recipe::input).collect(Ordered.toSet());
        return items -> {
            items.forEach(village.stockpile()::deposit);
            long finished = items.entrySet().stream()
                    .filter(item -> !rawGoods.contains(item.getKey()))
                    .mapToLong(Map.Entry::getValue)
                    .sum();
            long crafted = recipes.stream().mapToLong(recipe -> recipe.craftAll(village.stockpile())).sum();
            village.workLedger().recordDelivery(job, finished + crafted);
            repository.save(village);
        };
    }
}
