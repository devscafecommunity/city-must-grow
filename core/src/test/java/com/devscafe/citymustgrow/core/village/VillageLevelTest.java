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
}
