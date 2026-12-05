package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ErrandTaskTest {

    /** Walks one block along x per step towards its target, unless stuck. */
    private static final class Walker implements WorkerBody {
        Position at = Position.ORIGIN;
        boolean stuck;

        @Override
        public Position position() {
            return at;
        }

        @Override
        public void walkTo(Position target) {
            if (!stuck) {
                at = new Position(at.x() + Integer.signum(target.x() - at.x()), at.y(), at.z());
            }
        }

        @Override
        public boolean isNear(Position target, double distance) {
            return at.distanceSquared(target) <= distance * distance;
        }
    }

    @Test
    void the_worker_walks_there_and_does_it_once() {
        var body = new Walker();
        var done = new AtomicInteger();
        var errand = new ErrandTask(body, new Position(10, 0, 0), done::incrementAndGet);

        for (int i = 0; i < 20; i++) {
            errand.step();
        }

        assertThat(done).hasValue(1);
        assertThat(errand.finished()).isTrue();
        assertThat(body.at.x()).isEqualTo(7);
    }

    @Test
    void a_place_nobody_reaches_is_given_up() {
        var body = new Walker();
        body.stuck = true;
        var done = new AtomicInteger();
        var errand = new ErrandTask(body, new Position(10, 0, 0), done::incrementAndGet);

        for (int i = 0; i <= ErrandTask.PATIENCE; i++) {
            errand.step();
        }

        assertThat(errand.finished()).isTrue();
        assertThat(done).hasValue(0);
    }

    @Test
    void a_stopped_errand_is_not_done() {
        var done = new AtomicInteger();
        var errand = new ErrandTask(new Walker(), new Position(1, 0, 0), done::incrementAndGet);

        errand.stop();
        errand.step();

        assertThat(errand.finished()).isTrue();
        assertThat(done).hasValue(0);
    }
}
