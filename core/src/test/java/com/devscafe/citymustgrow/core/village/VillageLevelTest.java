package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillageLevelTest {

    private static final ResourceId FARM = ResourceId.parse("citymustgrow:farm");

    private static Village village() {
        return Village.found(new VillageId(new UUID(0, 9)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Escala", 1L, 0L);
    }

    @Test
    void a_village_is_founded_a_hamlet_however_many_people_it_has() {
        var village = village();
        village.growPopulation(60);

        assertThat(village.level()).isEqualTo(VillageLevel.HAMLET);
        assertThat(VillageLevel.of(village)).isEqualTo(VillageLevel.HAMLET);
    }

    @Test
    void a_level_once_reached_is_never_lost() {
        var village = village();

        assertThat(village.raiseLevel(VillageLevel.TOWN)).isTrue();
        assertThat(village.raiseLevel(VillageLevel.VILLAGE)).isFalse();
        assertThat(village.raiseLevel(VillageLevel.TOWN)).isFalse();

        assertThat(village.level()).isEqualTo(VillageLevel.TOWN);
    }

    @Test
    void a_debug_level_is_set_up_or_down_and_the_village_rises_from_there() {
        var village = village();
        village.raiseLevel(VillageLevel.CITY);

        village.setLevel(VillageLevel.VILLAGE);

        assertThat(village.level()).isEqualTo(VillageLevel.VILLAGE);
        assertThat(village.raiseLevel(VillageLevel.TOWN)).isTrue();
        assertThat(Village.restore(village.snapshot()).level()).isEqualTo(VillageLevel.TOWN);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> village.setLevel(0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_level_is_kept_with_the_village() {
        var village = village();
        village.raiseLevel(VillageLevel.CITY);

        assertThat(village.snapshot().level()).isEqualTo(VillageLevel.CITY);
        assertThat(Village.restore(village.snapshot()).level()).isEqualTo(VillageLevel.CITY);
        assertThat(Village.restore(village.snapshot().withLevel(0)).level()).isEqualTo(VillageLevel.HAMLET);
    }

    @Test
    void a_hall_under_way_does_not_count_yet() {
        var village = village();
        var hall = new Lot(VillageLevel.TOWN_HALL, Position.ORIGIN, 9, 9);
        village.plan().add(hall);
        village.startConstruction(new Construction(hall, ResourceId.parse("hall"), 0));

        assertThat(VillageLevel.hasTownHall(village)).isFalse();

        village.finishConstruction();

        assertThat(VillageLevel.hasTownHall(village)).isTrue();
    }

    @Test
    void only_the_buildings_that_stand_are_counted() {
        var village = village();
        var rising = new Lot(FARM, new Position(20, 0, 0), 9, 9);
        village.plan().add(new Lot(FARM, Position.ORIGIN, 9, 9));
        village.plan().add(rising);
        village.startConstruction(new Construction(rising, ResourceId.parse("farm"), 0));

        assertThat(village.standing(FARM)).isEqualTo(1);
        assertThat(village.standing(VillageLevel.TOWN_HALL)).isZero();
    }

    @Test
    void a_manor_and_a_castle_are_the_town_hall_too() {
        var village = village();
        village.plan().add(new Lot(VillageLevel.MANOR, Position.ORIGIN, 19, 15));

        assertThat(VillageLevel.isTownHall(VillageLevel.MANOR)).isTrue();
        assertThat(VillageLevel.isTownHall(VillageLevel.CASTLE)).isTrue();
        assertThat(VillageLevel.isTownHall(FARM)).isFalse();
        assertThat(VillageLevel.hasTownHall(village)).isTrue();
        assertThat(VillageLevel.townHalls(village)).isEqualTo(1);
        assertThat(VillageLevel.townHallLots(village)).isEqualTo(1);
    }

    @Test
    void a_town_hall_being_improved_into_a_manor_is_still_the_town_hall() {
        var village = village();
        var hall = new Lot(VillageLevel.TOWN_HALL, Position.ORIGIN, 15, 13);
        village.plan().add(hall);
        var manor = new Lot(VillageLevel.MANOR, new Position(-2, 0, -1), 19, 15);
        village.plan().replace(hall, manor);
        village.startConstruction(Construction.upgrade(manor, ResourceId.parse("manor"), 0,
                new Construction.Replaced(hall, ResourceId.parse("hall"), 0)));

        assertThat(village.standing(VillageLevel.MANOR)).isZero();
        assertThat(VillageLevel.hasTownHall(village)).isTrue();
        assertThat(Storage.capacity(village)).isEqualTo(Storage.BASE + Storage.TOWN_HALL);

        village.finishConstruction();

        assertThat(VillageLevel.townHalls(village)).isEqualTo(1);
    }

    @Test
    void a_house_being_improved_is_no_town_hall() {
        var village = village();
        var house = new Lot(FARM, Position.ORIGIN, 5, 5);
        village.plan().add(house);
        var bigger = new Lot(FARM, Position.ORIGIN, 7, 7);
        village.plan().replace(house, bigger);
        village.startConstruction(Construction.upgrade(bigger, ResourceId.parse("barn"), 0,
                new Construction.Replaced(house, ResourceId.parse("shed"), 0)));

        assertThat(VillageLevel.hasTownHall(village)).isFalse();
    }
}
