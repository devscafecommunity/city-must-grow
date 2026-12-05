package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillageTierTest {

    private static Village village(int population) {
        var village = Village.found(new VillageId(new UUID(0, 9)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Escala", 1L, 0L);
        village.growPopulation(population);
        return village;
    }

    @Test
    void without_its_town_hall_a_village_is_a_hamlet_however_big() {
        assertThat(VillageTier.of(village(60))).isEqualTo(VillageTier.HAMLET);
    }

    @Test
    void the_hall_makes_a_village_and_people_make_a_town_then_a_city() {
        var hall = new Lot(VillageTier.TOWN_HALL, Position.ORIGIN, 9, 9);
        var small = village(5);
        var town = village(VillageTier.TOWN_POPULATION);
        var city = village(VillageTier.CITY_POPULATION);
        small.plan().add(hall);
        town.plan().add(hall);
        city.plan().add(hall);

        assertThat(VillageTier.of(small)).isEqualTo(VillageTier.VILLAGE);
        assertThat(VillageTier.of(town)).isEqualTo(VillageTier.TOWN);
        assertThat(VillageTier.of(city)).isEqualTo(VillageTier.CITY);
    }

    @Test
    void a_hall_under_way_does_not_count_yet() {
        var village = village(5);
        var hall = new Lot(VillageTier.TOWN_HALL, Position.ORIGIN, 9, 9);
        village.plan().add(hall);
        village.startConstruction(new Construction(hall, ResourceId.parse("hall"), 0));

        assertThat(VillageTier.hasTownHall(village)).isFalse();
    }
}
