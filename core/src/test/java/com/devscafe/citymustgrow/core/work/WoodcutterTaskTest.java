package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WoodcutterTaskTest {

    private static final Position HOME = new Position(0, 64, 0);

    private final FakeWorld world = new FakeWorld(HOME);
    private final List<Map<ResourceId, Integer>> deliveries = new ArrayList<>();
    private final WoodcutterTask task = new WoodcutterTask(world, world, HOME, deliveries::add,
            WoodcutterTask.Settings.defaults());

    private void run(int steps) {
        for (int i = 0; i < steps; i++) {
            task.step();
        }
    }

    private int delivered() {
        return deliveries.stream().flatMap(d -> d.values().stream()).mapToInt(Integer::intValue).sum();
    }

    @Test
    void fells_a_whole_tree_replants_it_and_delivers_the_logs_home() {
        var tree = world.plantTree(20, 0, 5);

        run(40);

        assertThat(world.logs).isEmpty();
        assertThat(world.replanted).extracting(Tree::base).containsExactly(tree.base());
        assertThat(deliveries).containsExactly(Map.of(FakeWorld.OAK_LOG, 5));
        assertThat(task.phase()).isEqualTo(WoodcutterTask.Phase.SEARCHING);
    }

    @Test
    void returns_home_when_carrying_a_full_load_and_comes_back_for_the_rest() {
        var capacity = WoodcutterTask.Settings.defaults().carryCapacity();
        world.plantTree(12, 0, capacity + 4);

        run(120);

        assertThat(deliveries).extracting(d -> d.get(FakeWorld.OAK_LOG)).containsExactly(capacity, 4);
        assertThat(world.logs).isEmpty();
    }

    @Test
    void logs_removed_by_someone_else_are_skipped_and_not_counted() {
        var tree = world.plantTree(8, 0, 4);
        world.logs.remove(tree.logs().get(3));
        world.logs.remove(tree.logs().get(2));

        run(30);

        assertThat(delivered()).isEqualTo(2);
    }

    @Test
    void without_trees_it_waits_between_searches() {
        run(50);

        assertThat(world.searches).isLessThanOrEqualTo(50 / WoodcutterTask.Settings.defaults().searchCooldownSteps() + 1);
        assertThat(deliveries).isEmpty();
    }

    @Test
    void gives_up_a_tree_it_cannot_reach() {
        world.plantTree(30, 0, 3);
        world.stuck = true;

        run(WoodcutterTask.Settings.defaults().walkTimeoutSteps() + 2);

        assertThat(task.phase()).isEqualTo(WoodcutterTask.Phase.SEARCHING);
        assertThat(world.logs).hasSize(3);
    }

    @Test
    void a_worker_stuck_on_the_way_home_still_delivers_after_the_timeout() {
        world.plantTree(8, 0, 2);
        run(6); // reach and fell the small tree
        world.stuck = true;

        run(WoodcutterTask.Settings.defaults().walkTimeoutSteps() + 2);

        assertThat(delivered()).isEqualTo(2);
    }

    @Test
    void ignores_trees_beyond_the_search_radius() {
        world.plantTree(WoodcutterTask.Settings.defaults().searchRadius() + 10, 0, 3);

        run(30);

        assertThat(world.logs).hasSize(3);
    }

    @Test
    void stop_delivers_what_is_being_carried() {
        world.plantTree(4, 0, 6);
        run(4);
        var carriedBefore = new HashMap<>(task.carried());

        task.stop();

        assertThat(carriedBefore).isNotEmpty();
        assertThat(deliveries).containsExactly(carriedBefore);
        assertThat(task.carried()).isEmpty();
    }
}
