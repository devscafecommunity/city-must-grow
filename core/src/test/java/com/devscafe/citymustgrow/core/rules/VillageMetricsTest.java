package com.devscafe.citymustgrow.core.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.village.Construction;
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
    void counts_apart_the_buildings_that_stand() {
        var farm = ResourceId.parse("citymustgrow:farm");
        var rising = new Lot(farm, new Position(-10, 0, 0), 5, 5);
        village.plan().add(new Lot(farm, new Position(10, 0, 0), 5, 5));
        village.plan().add(rising);
        village.startConstruction(new Construction(rising, ResourceId.parse("farm"), 0));

        assertThat(metrics.value("buildings.citymustgrow:farm")).isEqualTo(2);
        assertThat(metrics.value("built.citymustgrow:farm")).isEqualTo(1);
    }

    @Test
    void a_building_of_a_higher_grade_counts_for_its_lower_grades() {
        village.plan().add(new Lot(ResourceId.parse("citymustgrow:forge_3"), new Position(10, 0, 0), 10, 13));
        village.plan().add(new Lot(ResourceId.parse("citymustgrow:forge"), new Position(-10, 0, 0), 10, 13));

        assertThat(metrics.value("built.citymustgrow:forge")).isEqualTo(2);
        assertThat(metrics.value("buildings.citymustgrow:forge_2")).isEqualTo(1);
        assertThat(metrics.value("built.citymustgrow:forge_3")).isEqualTo(1);
        assertThat(metrics.value("built.citymustgrow:mason")).isZero();
    }

    @Test
    void a_manor_counts_as_the_town_hall_but_not_the_other_way_round() {
        var manor = new Lot(com.devscafe.citymustgrow.core.village.VillageLevel.MANOR, new Position(10, 0, 0), 19, 15);
        village.plan().add(manor);

        assertThat(metrics.value("buildings.citymustgrow:town_hall")).isEqualTo(1);
        assertThat(metrics.value("built.citymustgrow:town_hall")).isEqualTo(1);
        assertThat(metrics.value("built.citymustgrow:manor")).isEqualTo(1);
        assertThat(metrics.value("buildings.citymustgrow:castle")).isZero();
    }

    @Test
    void exposes_the_level_the_village_has_reached() {
        assertThat(metrics.value("level")).isEqualTo(1);

        village.raiseLevel(3);

        assertThat(metrics.value("level")).isEqualTo(3);
    }

    @Test
    void falls_back_on_other_metrics_for_the_names_it_does_not_know() {
        var both = metrics.orElse(Metrics.of(Map.of("guards", 4.0, "population", 99.0)));
        village.growPopulation(5);

        assertThat(both.knows("guards")).isTrue();
        assertThat(both.value("guards")).isEqualTo(4);
        assertThat(both.value("population")).isEqualTo(5);
        assertThat(both.knows("mood")).isFalse();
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
