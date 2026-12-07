package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A {@link GatheringTask} over {@link TreeFelling}: the woodcutter. */
class WoodcutterTaskTest {

    private static final Position HOME = new Position(0, 64, 0);
    private static final GatheringTask.Settings SETTINGS = GatheringTask.Settings.forTrees();

    private final FakeWorld world = new FakeWorld(HOME);
    private final List<Map<ResourceId, Integer>> deliveries = new ArrayList<>();
    private final GatheringTask task = new GatheringTask(new TreeFelling(world, 0), world, HOME, deliveries::add, SETTINGS);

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
        assertThat(task.phase()).isEqualTo(GatheringTask.Phase.SEARCHING);
    }

    @Test
    void returns_home_when_carrying_a_full_load_and_comes_back_for_the_rest() {
        world.plantTree(12, 0, SETTINGS.carryCapacity() + 4);

        run(120);

        assertThat(deliveries).extracting(d -> d.get(FakeWorld.OAK_LOG)).containsExactly(SETTINGS.carryCapacity(), 4);
        assertThat(world.logs).isEmpty();
    }

    @Test
    void a_tree_exactly_as_big_as_a_full_load_is_still_replanted() {
        var tree = world.plantTree(8, 0, SETTINGS.carryCapacity());

        run(80);

        assertThat(world.logs).isEmpty();
        assertThat(world.replanted).extracting(Tree::base).containsExactly(tree.base());
    }

    @Test
    void fells_neighbouring_trees_before_walking_home() {
        world.plantTree(20, 0, 3);
        world.plantTree(22, 0, 3);

        run(80);

        assertThat(world.logs).isEmpty();
        assertThat(deliveries).containsExactly(Map.of(FakeWorld.OAK_LOG, 6));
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

        assertThat(world.searches).isLessThanOrEqualTo(50 / SETTINGS.searchCooldownSteps() + 1);
        assertThat(deliveries).isEmpty();
    }

    @Test
    void gives_up_a_tree_it_cannot_reach() {
        world.plantTree(30, 0, 3);
        world.stuck = true;

        run(SETTINGS.walkTimeoutSteps() + 2);

        assertThat(task.phase()).isEqualTo(GatheringTask.Phase.SEARCHING);
        assertThat(world.logs).hasSize(3);
    }

    @Test
    void an_unreachable_tree_does_not_block_the_reachable_ones_behind_it() {
        var blocked = world.plantTree(6, 0, 3);
        world.unreachable.add(blocked.base());
        world.plantTree(16, 0, 2);

        run(SETTINGS.walkTimeoutSteps() + 60);

        assertThat(delivered()).isEqualTo(2);
        assertThat(world.logs).containsExactlyInAnyOrderElementsOf(blocked.logs());
    }

    @Test
    void a_worker_stuck_on_the_way_home_still_delivers_after_the_timeout() {
        world.plantTree(8, 0, 2);
        run(6); // reach and fell the small tree
        world.stuck = true;

        run(SETTINGS.walkTimeoutSteps() + 5); // finish the site, look for more, then the walk home times out

        assertThat(delivered()).isEqualTo(2);
    }

    @Test
    void ignores_trees_beyond_the_search_radius() {
        world.plantTree(SETTINGS.searchRadius() + 10, 0, 3);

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

    @Test
    void the_farthest_trees_are_always_left_standing() {
        var near = world.plantTree(6, 0, 2);
        var middle = world.plantTree(12, 0, 2);
        world.plantTree(18, 0, 2);
        world.plantTree(24, 0, 2);
        var thinning = new GatheringTask(new TreeFelling(world), world, HOME, deliveries::add, SETTINGS);

        for (int i = 0; i < 200; i++) {
            thinning.step();
        }

        assertThat(world.replanted).containsExactly(near, middle);
        assertThat(world.logs).hasSize(4);
    }

    @Test
    void a_worker_that_stops_moving_gives_up_long_before_the_timeout() {
        world.plantTree(30, 0, 3);
        run(2);
        world.stuck = true;

        run(GatheringTask.STUCK_STEPS + 2);

        assertThat(task.phase()).isEqualTo(GatheringTask.Phase.SEARCHING);
        assertThat(world.logs).hasSize(3);
    }

    @Test
    void a_tree_one_worker_could_not_reach_is_not_tried_by_the_next() {
        var blocked = world.plantTree(6, 0, 3);
        world.unreachable.add(blocked.base());
        long[] clock = {0};
        var shared = new UnreachablePlaces(() -> clock[0], 1_000);
        var first = new GatheringTask(new TreeFelling(world, 0), world, HOME, deliveries::add, SETTINGS, shared);
        for (int i = 0; i < SETTINGS.walkTimeoutSteps(); i++) {
            first.step();
        }
        assertThat(shared.isAvoided(blocked.base())).isTrue();

        world.position = HOME;
        var next = new GatheringTask(new TreeFelling(world, 0), world, HOME, deliveries::add, SETTINGS, shared);
        next.step();

        assertThat(next.phase()).isEqualTo(GatheringTask.Phase.SEARCHING);
        clock[0] = 1_000;
        for (int i = 0; i < SETTINGS.searchCooldownSteps(); i++) {
            next.step();
        }
        assertThat(next.phase()).as("tried again once the time is up").isEqualTo(GatheringTask.Phase.WALKING);
    }
}
