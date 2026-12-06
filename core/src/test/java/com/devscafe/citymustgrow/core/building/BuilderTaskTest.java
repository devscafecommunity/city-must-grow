package com.devscafe.citymustgrow.core.building;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.ConstructionWorld.Result;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.work.WorkerBody;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BuilderTaskTest {

    private static final Blueprint HUT = Blueprints.hut(4, 3, 4, Facing.WEST);
    private static final Lot LOT = new Lot(HUT.id(), new Position(20, 63, 0), 4, 4);

    /** A world where every placement changes something unless told otherwise. */
    private static final class FakeWorld implements ConstructionWorld, WorkerBody {
        final List<Position> placed = new ArrayList<>();
        final Set<Position> occupied = new HashSet<>();
        boolean loaded = true;
        boolean airIsNoop = true;
        int effort = 1;
        Position position = new Position(0, 64, 0);

        @Override
        public int effort(Blueprint blueprint, Placement placement) {
            return effort;
        }

        @Override
        public Result place(Position at, Blueprint blueprint, Placement placement, int rotation) {
            if (!loaded) {
                return Result.UNLOADED;
            }
            if (occupied.contains(at)) {
                return Result.SKIPPED;
            }
            if (placement.kind() != Placement.Kind.SOLID && airIsNoop) {
                return Result.UNCHANGED;
            }
            placed.add(at);
            return Result.PLACED;
        }

        @Override
        public Position position() {
            return position;
        }

        @Override
        public void walkTo(Position target) {
            position = target;
        }

        @Override
        public boolean isNear(Position target, double distance) {
            return position.distanceSquared(target) <= distance * distance;
        }
    }

    private final FakeWorld world = new FakeWorld();
    private final List<String> events = new ArrayList<>();
    private final Construction construction = new Construction(LOT, HUT.id(), 0);

    private BuilderTask task() {
        return new BuilderTask(construction, HUT, world, world, () -> events.add("progress"), () -> events.add("done"));
    }

    private static long solids() {
        return HUT.placements().stream().filter(p -> p.kind() == Placement.Kind.SOLID).count();
    }

    private static void run(BuilderTask task, int steps) {
        for (int i = 0; i < steps; i++) {
            task.step();
        }
    }

    @Test
    void a_hard_block_takes_the_builder_more_turns() {
        world.position = new Position(22, 64, 2);
        world.effort = 3;
        var task = task();

        run(task, 1 + 6); // reach the lot, then three turns per block

        assertThat(world.placed).hasSize(2);
        run(task, 3);
        assertThat(world.placed).hasSize(3);
    }

    @Test
    void walks_to_the_lot_and_places_one_block_per_step_until_done() {
        var task = task();

        run(task, 2 + (int) solids() + 1);

        assertThat(world.placed).hasSize((int) solids()).doesNotHaveDuplicates();
        assertThat(events).endsWith("done").containsOnlyOnce("done");
        assertThat(task.finished()).isTrue();
        assertThat(construction.stepsDone()).isEqualTo(BuildOrder.steps(HUT).size());
    }

    @Test
    void steps_with_nothing_to_do_do_not_take_a_turn() {
        var task = task();

        run(task, 2 + 3);

        assertThat(world.placed).hasSize(3);
    }

    @Test
    void waits_while_the_lot_is_unloaded_and_resumes_where_it_stopped() {
        var task = task();
        run(task, 12);
        int before = world.placed.size();
        world.loaded = false;

        run(task, 20);
        assertThat(world.placed).hasSize(before);

        world.loaded = true;
        var resumed = task(); // e.g. after a server restart: progress lives in the construction
        run(resumed, 400);
        assertThat(world.placed).hasSize((int) solids()).doesNotHaveDuplicates();
    }

    @Test
    void blocks_someone_else_built_in_the_way_are_left_alone() {
        var blocked = Orientation.place(LOT, HUT, 0, new Placement(0, 0, 0, 1, Placement.Kind.SOLID));
        world.occupied.add(blocked);

        run(task(), 400);

        assertThat(world.placed).doesNotContain(blocked).hasSize((int) solids() - 1);
        assertThat(events).contains("done");
    }
}
