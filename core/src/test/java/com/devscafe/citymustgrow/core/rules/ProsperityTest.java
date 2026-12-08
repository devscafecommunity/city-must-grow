package com.devscafe.citymustgrow.core.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProsperityTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final Diet DIET = new Diet(Map.of(BREAD, 4), 2);

    private final Village village = Village.found(new VillageId(new UUID(0, 3)),
            VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Fartura", 1L, 0L);
    private int nextLot;

    private Lot lot(String building) {
        var lot = new Lot(ResourceId.parse(building), new Position(20 * nextLot++, 0, 0), 5, 5);
        village.plan().add(lot);
        return lot;
    }

    @Test
    void a_village_of_nobody_has_none_whatever_it_holds() {
        village.updateHomes(10);
        village.stockpile().deposit(Storage.MONEY, 500);

        assertThat(Prosperity.of(village, DIET)).isEqualTo(Prosperity.Parts.NONE);
    }

    @Test
    void a_poor_hamlet_has_none() {
        village.growPopulation(4);
        village.updateHomes(4);

        assertThat(Prosperity.of(village, DIET).total()).isZero();
    }

    @Test
    void each_part_grows_with_what_the_village_has_up_to_its_ceiling() {
        village.growPopulation(8); // eats 16 a day
        village.updateHomes(9); // one free bed of the two a quarter asks for
        village.stockpile().deposit(BREAD, 12); // 48 nutrition: three days of six
        village.stockpile().deposit(Storage.MONEY, 16); // half of 4 a villager
        lot("citymustgrow:town_hall");
        lot("citymustgrow:farm");
        lot("citymustgrow:farm");

        var parts = Prosperity.of(village, DIET);

        assertThat(parts).isEqualTo(new Prosperity.Parts(12, 7, 7, 0, 10));
        assertThat(parts.total()).isEqualTo(36);
    }

    @Test
    void plenty_of_one_thing_never_makes_up_for_none_of_another() {
        village.growPopulation(8);
        village.updateHomes(8);
        village.stockpile().deposit(BREAD, 10_000);
        village.stockpile().deposit(Storage.MONEY, 10_000);

        var parts = Prosperity.of(village, DIET);

        assertThat(parts.food()).isEqualTo(Prosperity.FOOD);
        assertThat(parts.treasury()).isEqualTo(Prosperity.TREASURY);
        assertThat(parts.beds()).isZero();
        assertThat(parts.total()).isEqualTo(Prosperity.FOOD + Prosperity.TREASURY + 1); // bread is one kind of goods
    }

    @Test
    void a_thriving_town_reaches_the_top() {
        village.growPopulation(8);
        village.updateHomes(12);
        village.stockpile().deposit(BREAD, 100);
        village.stockpile().deposit(Storage.MONEY, 64);
        for (var good : List.of("oak_log", "cobblestone", "coal", "wheat", "iron_ingot", "carrot", "wool")) {
            village.stockpile().deposit(ResourceId.parse(good), Prosperity.A_FAIR_AMOUNT);
        }
        for (var building : List.of("town_hall", "house", "farm", "storehouse", "market", "well")) {
            lot("citymustgrow:" + building);
        }

        assertThat(Prosperity.of(village, DIET).total()).isEqualTo(100);
        assertThat(VillageMetrics.of(village, DIET).value("prosperity")).isEqualTo(100);
    }

    @Test
    void only_buildings_that_stand_count_and_a_plot_is_no_building() {
        village.growPopulation(4);
        lot("citymustgrow:farm");
        var rising = lot("citymustgrow:house");
        village.startConstruction(new Construction(rising, ResourceId.parse("hut"), 0));
        village.plan().add(new Lot(Plots.of(ResourceId.parse("citymustgrow:town_hall")), new Position(200, 0, 0), 9, 9));

        assertThat(Prosperity.of(village, DIET).buildings()).isEqualTo(Prosperity.BUILDINGS / Prosperity.FULL_BUILDINGS);
    }
}
