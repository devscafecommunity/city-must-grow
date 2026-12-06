package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** A {@link GatheringTask} over {@link CropHarvesting}: the farmer. */
class FarmerTaskTest {

    private static final Position HOME = new Position(0, 64, 0);
    private static final GatheringTask.Settings SETTINGS = GatheringTask.Settings.forCrops();

    private final FakeWorld world = new FakeWorld(HOME);
    private final List<Map<ResourceId, Integer>> deliveries = new ArrayList<>();
    private final GatheringTask task = new GatheringTask(new CropHarvesting(world), world, HOME, deliveries::add, SETTINGS);

    private void run(int steps) {
        for (int i = 0; i < steps; i++) {
            task.step();
        }
    }

    @Test
    void harvests_a_whole_field_in_one_trip_and_delivers_the_crop() {
        for (int x = 10; x < 13; x++) {
            for (int z = 0; z < 3; z++) {
                world.ripenCrop(x, z);
            }
        }

        run(60);

        assertThat(world.ripeCrops).isEmpty();
        assertThat(world.harvested).hasSize(9);
        assertThat(deliveries).containsExactly(Map.of(FakeWorld.WHEAT, 9));
    }

    @Test
    void a_full_load_is_brought_home_before_finishing_the_field() {
        int field = SETTINGS.carryCapacity() + 3;
        for (int i = 0; i < field; i++) {
            world.ripenCrop(10 + i % 5, i / 5);
        }

        run(150);

        assertThat(deliveries).extracting(d -> d.get(FakeWorld.WHEAT)).containsExactly(SETTINGS.carryCapacity(), 3);
    }

    @Test
    void crops_harvested_by_someone_else_meanwhile_are_not_counted() {
        var crop = world.ripenCrop(12, 0);
        world.ripenCrop(13, 0);
        run(2); // found the field and started walking
        world.ripeCrops.remove(crop);

        run(40);

        assertThat(deliveries).containsExactly(Map.of(FakeWorld.WHEAT, 1));
    }

    @Test
    void ignores_crops_beyond_the_search_radius() {
        world.ripenCrop(SETTINGS.searchRadius() + 5, 0);

        run(40);

        assertThat(world.harvested).isEmpty();
        assertThat(deliveries).isEmpty();
    }

    @Test
    void sows_bare_farmland_with_seeds_from_the_stock_after_the_harvest() {
        var stock = new Stockpile();
        stock.deposit(ResourceId.parse("wheat_seeds"), 2);
        var sowing = new GatheringTask(new CropHarvesting(world, Optional.of(Seeds.vanilla(stock))), world, HOME,
                deliveries::add, SETTINGS);
        world.ripenCrop(10, 0);
        for (int z = 1; z < 4; z++) {
            world.bareFarmland.add(new Position(10, 64, z));
        }

        for (int i = 0; i < 80; i++) {
            sowing.step();
        }

        assertThat(world.harvested).hasSize(1);
        assertThat(world.sown).hasSize(2).containsValue(ResourceId.parse("wheat_seeds"));
        assertThat(world.bareFarmland).hasSize(1);
        assertThat(stock.amount(ResourceId.parse("wheat_seeds"))).isZero();
    }

    @Test
    void without_seeds_the_farmer_does_not_walk_to_bare_farmland() {
        var sowing = new GatheringTask(new CropHarvesting(world, Optional.of(Seeds.vanilla(new Stockpile()))), world,
                HOME, deliveries::add, SETTINGS);
        world.bareFarmland.add(new Position(12, 64, 0));

        for (int i = 0; i < 20; i++) {
            sowing.step();
        }

        assertThat(world.position()).isEqualTo(HOME);
        assertThat(world.sown).isEmpty();
    }
}
