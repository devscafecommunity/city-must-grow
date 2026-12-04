package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Objects;
import java.util.Optional;

/** Use case: reserve land for a new building in a village's plan. */
public final class LotPlanning {

    private final VillageRepository repository;
    private final LotPlanner planner;

    public LotPlanning(VillageRepository repository, LotPlanner planner) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.planner = Objects.requireNonNull(planner, "planner");
    }

    public Optional<Lot> reserve(Village village, ResourceId building, int width, int depth, Terrain terrain) {
        var lot = planner.plan(building, width, depth, village.site().center(), village.plan(), terrain);
        lot.ifPresent(reserved -> {
            village.plan().add(reserved);
            repository.save(village);
        });
        return lot;
    }
}
