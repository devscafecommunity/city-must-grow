package com.devscafe.citymustgrow.core.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillageMetricsTest {

    private final Village village = Village.found(new VillageId(new UUID(0, 1)),
            VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "A", 1L, 48_000L);
    private final Metrics metrics = VillageMetrics.of(village, DefaultEconomy.create().diet());

    @Test
    void exposes_population_housing_food_and_time() {
        village.growPopulation(5);
        village.updateHomes(8);
        village.stockpile().deposit(ResourceId.parse("bread"), 5); // 20 nutrition, need 10/day

        assertThat(metrics.value("population")).isEqualTo(5);
        assertThat(metrics.value("homes")).isEqualTo(8);
        assertThat(metrics.value("free_homes")).isEqualTo(3);
        assertThat(metrics.value("food")).isEqualTo(20);
        assertThat(metrics.value("food_days")).isEqualTo(2);
        assertThat(metrics.value("day")).isEqualTo(2);
    }

    @Test
    void exposes_stock_and_workers_by_id() {
        village.stockpile().deposit(ResourceId.parse("oak_log"), 12);
        village.workforce().assign(Map.of(DefaultEconomy.FARMER, 3));

        assertThat(metrics.value("stock.minecraft:oak_log")).isEqualTo(12);
        assertThat(metrics.value("stock.oak_log")).isEqualTo(12);
        assertThat(metrics.value("workers.minecraft:farmer")).isEqualTo(3);
        assertThat(metrics.value("workers.citymustgrow:miner")).isZero();
    }

    @Test
    void counts_planned_buildings_by_kind() {
        var house = ResourceId.parse("citymustgrow:house");
        village.plan().add(new Lot(house, new Position(10, 0, 0), 5, 5));
        village.plan().add(new Lot(house, new Position(-10, 0, 0), 5, 5));

        assertThat(metrics.value("buildings.citymustgrow:house")).isEqualTo(2);
        assertThat(metrics.value("buildings.citymustgrow:farm")).isZero();
    }

    @Test
    void knows_which_names_exist() {
        assertThat(metrics.knows("food_days")).isTrue();
        assertThat(metrics.knows("stock.minecraft:anything")).isTrue();
        assertThat(metrics.knows("stock.Not Valid")).isFalse();
        assertThat(metrics.knows("happiness")).isFalse();
    }

    @Test
    void an_empty_village_has_no_food_pressure() {
        assertThat(metrics.value("food_days")).isEqualTo(VillageMetrics.PLENTY_OF_DAYS);
    }
}
