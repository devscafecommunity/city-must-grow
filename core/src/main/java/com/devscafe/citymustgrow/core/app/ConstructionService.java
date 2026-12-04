package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.economy.ItemGroups;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.economy.Payment;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Objects;

/**
 * Use case: a village starts and finishes buildings. Starting needs a free lot and the whole
 * material cost, paid up front from the stock (nothing is paid without land, nothing is reserved
 * without the materials); the building then faces the village center.
 */
public final class ConstructionService {

    public enum Outcome { STARTED, BUSY, CANNOT_AFFORD, NO_ROOM, NO_TEMPLATE }

    private final VillageRepository repository;
    private final LotPlanner planner;
    private final MaterialCosts costs;
    private final ItemGroups groups;

    public ConstructionService(VillageRepository repository, LotPlanner planner, MaterialCosts costs, ItemGroups groups) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.planner = Objects.requireNonNull(planner, "planner");
        this.costs = Objects.requireNonNull(costs, "costs");
        this.groups = Objects.requireNonNull(groups, "groups");
    }

    /** Starts a building known only by its blueprint (the lot is recorded under the blueprint id). */
    public Outcome start(Village village, Blueprint blueprint, Terrain terrain) {
        return start(village, blueprint.id(), blueprint, terrain);
    }

    /** Starts a building of kind {@code building} (e.g. {@code citymustgrow:house}) from {@code blueprint}. */
    public Outcome start(Village village, ResourceId building, Blueprint blueprint, Terrain terrain) {
        if (village.construction().isPresent()) {
            return Outcome.BUSY;
        }
        var cost = costs.costOf(blueprint.bill());
        if (!Payment.canPay(village.stockpile(), cost, groups)) {
            return Outcome.CANNOT_AFFORD;
        }
        var center = village.site().center();
        var lot = planner.plan(building, blueprint.width(), blueprint.depth(), center, village.plan(), terrain);
        if (lot.isEmpty()) {
            return Outcome.NO_ROOM;
        }
        Payment.tryPay(village.stockpile(), cost, groups);
        village.plan().add(lot.get());
        village.startConstruction(new Construction(lot.get(), blueprint.id(), Orientation.facingCenter(blueprint, lot.get(), center)));
        repository.save(village);
        return Outcome.STARTED;
    }

    public void finish(Village village) {
        village.finishConstruction();
        repository.save(village);
    }
}
