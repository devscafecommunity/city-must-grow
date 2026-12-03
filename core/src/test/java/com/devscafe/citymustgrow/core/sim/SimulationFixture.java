package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.UUID;

/** Builds villages and a standard simulator for simulation tests. */
final class SimulationFixture {

    static final ResourceId FOOD = ResourceId.parse("bread");
    static final long DAY = VillageSimulator.TICKS_PER_DAY;

    private SimulationFixture() {
    }

    static Village village(long worldSeed, int population, long food) {
        var village = Village.found(new VillageId(new UUID(1, 2)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Vale Verde", worldSeed, 0L);
        village.growPopulation(population);
        village.stockpile().deposit(FOOD, food);
        return village;
    }

    static VillageSimulator simulator() {
        return simulator(10_000);
    }

    static VillageSimulator simulator(int maxCatchUpDays) {
        return new VillageSimulator(List.of(
                new AbstractProduction(FOOD, 1.2),
                new FoodConsumption(FOOD, 1),
                new PopulationGrowth(FOOD, 3, 0.2)), maxCatchUpDays);
    }
}
