package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A {@link GatheringTask} over {@link Quarrying}: the miner. */
class MinerTaskTest {

    private static final Position HOME = new Position(0, 64, 0);
    private static final GatheringTask.Settings SETTINGS = GatheringTask.Settings.forRock();

    private final FakeWorld world = new FakeWorld(HOME);
    private final List<Map<ResourceId, Integer>> deliveries = new ArrayList<>();
    private final GatheringTask task = new GatheringTask(new Quarrying(world), world, HOME, deliveries::add, SETTINGS);

    private void run(int steps) {
        for (int i = 0; i < steps; i++) {
            task.step();
        }
    }

    private void cliff(int x, int fromZ, int toZ, int height) {
        for (int z = fromZ; z <= toZ; z++) {
            for (int y = 0; y < height; y++) {
                world.rock.add(new Position(x, 64 + y, z));
            }
        }
    }

    @Test
    void quarries_a_rock_face_and_delivers_the_stone() {
        cliff(14, 0, 2, 3);

        run(60);

        assertThat(world.rock).isEmpty();
        assertThat(deliveries).containsExactly(Map.of(FakeWorld.COBBLESTONE, 9));
    }

    @Test
    void never_quarries_next_to_the_village_center() {
        var nearCenter = new Position(Quarrying.KEEP_CLEAR_RADIUS - 1, 64, 0);
        world.rock.add(nearCenter);
        cliff(14, 0, 0, 1);

        run(60);

        assertThat(world.rock).containsExactly(nearCenter);
    }

    @Test
    void an_unreachable_patch_of_rock_is_given_up_as_a_whole() {
        cliff(10, 0, 6, 1); // 7 blocks: two give-ups cover it; block by block it would take seven
        world.rock.forEach(world.unreachable::add); // e.g. across a river
        var reachable = new Position(18, 64, 0);
        world.rock.add(reachable);

        run(2 * SETTINGS.walkTimeoutSteps() + 30);

        assertThat(world.rock).doesNotContain(reachable);
    }
}
