package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.port.StorehouseWorld;
import com.devscafe.citymustgrow.core.port.StorehouseWorld.Observation;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Objects;
import java.util.Optional;

/**
 * Use case: every village keeps a village chest in the world, the block that opens onto its stock.
 *
 * <p>Without one, the village builds it next to its center as soon as it has two logs to spare (a
 * chest costs eight planks). A chest that is gone (broken, burnt) is forgotten and built again; the
 * stock is untouched, the chest held nothing itself.
 */
public final class StorehouseKeeper {

    public static final int CHEST_COST_LOGS = 2;

    private final VillageRepository repository;
    private final StorehouseWorld world;

    public StorehouseKeeper(VillageRepository repository, StorehouseWorld world) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.world = Objects.requireNonNull(world, "world");
    }

    /** Scheduler job: keep every village's chest. */
    public void keepAll() {
        repository.all().forEach(this::keep);
    }

    public void keep(Village village) {
        boolean changed = village.storehouse()
                .map(storehouse -> {
                    boolean gone = world.observe(storehouse.chest()) == Observation.MISSING;
                    if (gone) {
                        village.loseStorehouse();
                    }
                    return gone;
                })
                .orElseGet(() -> build(village));
        if (changed) {
            repository.save(village);
        }
    }

    private boolean build(Village village) {
        var wood = spareLogs(village);
        if (wood.isEmpty()) {
            return false;
        }
        var spot = world.findChestSpot(village.site().center());
        if (spot.isEmpty() || !world.placeChest(spot.get())) {
            return false;
        }
        village.stockpile().withdrawUpTo(wood.get(), CHEST_COST_LOGS);
        village.establishStorehouse(spot.get());
        return true;
    }

    private Optional<ResourceId> spareLogs(Village village) {
        return village.stockpile().snapshot().entrySet().stream()
                .filter(entry -> entry.getValue() >= CHEST_COST_LOGS && world.isLog(entry.getKey()))
                .map(java.util.Map.Entry::getKey)
                .findFirst();
    }
}
