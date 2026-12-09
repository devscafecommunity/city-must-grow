package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.LevelLadder;
import com.devscafe.citymustgrow.core.rules.LevelRule;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillageProgressTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId FARM = ResourceId.parse("citymustgrow:farm");
    private static final ResourceId STOREHOUSE = ResourceId.parse("citymustgrow:storehouse");
    private static final Diet DIET = new Diet(Map.of(BREAD, 4), 2);
    /** The ladder the mod ships, as far as a walled town. */
    private static final LevelLadder LADDER = LevelLadder.of(List.of(
            LevelRule.of(2, "built.citymustgrow:town_hall >= 1"),
            LevelRule.of(3, "population >= 8", "built.citymustgrow:storehouse >= 1", "built.citymustgrow:farm >= 2",
                    "food_days >= 3"),
            LevelRule.of(4, "population >= 16", "guards >= 3", "wall_closed >= 1")), VillageProgress::isKnown);

    private final Village village = Village.found(new VillageId(new UUID(0, 4)),
            VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Degraus", 1L, 72_000L);
    private int nextLot;

    private Lot lot(ResourceId building) {
        var lot = new Lot(building, new Position(20 * nextLot++, 0, 0), 9, 9);
        village.plan().add(lot);
        return lot;
    }

    private void becomeATownInAllButLevel() {
        lot(VillageLevel.TOWN_HALL);
        lot(STOREHOUSE);
        lot(FARM);
        lot(FARM);
        village.growPopulation(8);
        village.stockpile().deposit(BREAD, 12); // 48 nutrition, 16 a day: three days
    }

    @Test
    void a_hamlet_stays_one_until_its_town_hall_stands() {
        var hall = lot(VillageLevel.TOWN_HALL);
        village.startConstruction(new Construction(hall, ResourceId.parse("hall"), 0));

        assertThat(VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN)).isEmpty();
        assertThat(village.level()).isEqualTo(VillageLevel.HAMLET);

        village.finishConstruction();

        assertThat(VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN)).hasValue(VillageLevel.VILLAGE);
        assertThat(village.level()).isEqualTo(VillageLevel.VILLAGE);
    }

    @Test
    void a_village_that_has_earned_several_levels_climbs_them_at_once() {
        becomeATownInAllButLevel();

        assertThat(VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN)).hasValue(VillageLevel.TOWN);
        assertThat(VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN)).isEmpty();
    }

    @Test
    void every_level_it_rises_to_is_written_in_its_chronicle() {
        becomeATownInAllButLevel();

        VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN);

        assertThat(village.life().chronicle().entries()).containsExactly(
                new Chronicle.Entry(3, VillageProgress.LEVEL_UP, VillageLevel.VILLAGE),
                new Chronicle.Entry(3, VillageProgress.LEVEL_UP, VillageLevel.TOWN));
    }

    @Test
    void a_town_that_loses_people_stays_a_town() {
        becomeATownInAllButLevel();
        VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN);

        village.shrinkPopulation(6);

        assertThat(VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN)).isEmpty();
        assertThat(village.level()).isEqualTo(VillageLevel.TOWN);
    }

    @Test
    void it_says_what_the_village_lacks_for_its_next_level_and_what_it_has() {
        lot(VillageLevel.TOWN_HALL);
        lot(FARM);
        village.growPopulation(5);
        village.stockpile().deposit(BREAD, 100);
        VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN);

        var missing = VillageProgress.missing(village, LADDER, DIET, VillageProgress.NOTHING_SEEN);

        assertThat(missing).extracting(LevelRule.Requirement::text).containsExactly("population >= 8",
                "built.citymustgrow:storehouse >= 1", "built.citymustgrow:farm >= 2");
        assertThat(VillageProgress.readings(village, missing.getFirst(), DIET, VillageProgress.NOTHING_SEEN))
                .containsExactly(Map.entry("population", 5.0));
        assertThat(VillageProgress.readings(village, missing.getLast(), DIET, VillageProgress.NOTHING_SEEN))
                .containsExactly(Map.entry("built.citymustgrow:farm", 1.0));
    }

    @Test
    void the_guards_and_the_wall_are_what_the_world_says_they_are() {
        becomeATownInAllButLevel();
        village.growPopulation(8);
        village.stockpile().deposit(BREAD, 12);
        VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN);

        assertThat(village.level()).isEqualTo(VillageLevel.TOWN);
        assertThat(VillageProgress.missing(village, LADDER, DIET, VillageProgress.seen(() -> 3, () -> false)))
                .extracting(LevelRule.Requirement::text).containsExactly("wall_closed >= 1");
        assertThat(VillageProgress.advance(village, LADDER, DIET, VillageProgress.seen(() -> 3, () -> true)))
                .hasValue(VillageLevel.WALLED_TOWN);
        assertThat(VillageProgress.missing(village, LADDER, DIET, VillageProgress.NOTHING_SEEN)).isEmpty();
    }

    @Test
    void the_world_is_asked_only_what_a_requirement_reads_and_only_once_the_ones_before_hold() {
        becomeATownInAllButLevel();
        VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN);
        var asked = new java.util.ArrayList<String>();
        var world = VillageProgress.seen(() -> {
            asked.add("guards");
            return 3;
        }, () -> {
            asked.add("wall");
            return true;
        });

        VillageProgress.advance(village, LADDER, DIET, world);

        assertThat(asked).as("eight people are not sixteen: nobody counts guards or walks the wall").isEmpty();
    }
}
