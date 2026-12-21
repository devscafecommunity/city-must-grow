package com.devscafe.citymustgrow.core.formation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Minecraft's way of facing: yaw 0 looks south (+z), 90 west (-x); the right hand is a quarter turn on. */
class GroundTest {

    @ParameterizedTest(name = "facing {0}: ahead ({1},{2}), right ({3},{4})")
    @CsvSource({
            "0, 0, 1, -1, 0",
            "90, -1, 0, 0, -1",
            "180, 0, -1, 1, 0",
            "-90, 1, 0, 0, 1",
            "270, 1, 0, 0, 1"})
    void ahead_and_to_the_right_by_the_facing(double facing, double aheadX, double aheadZ, double rightX, double rightZ) {
        var ground = new Ground(new Point(10, 64, 20), facing);
        var ahead = ground.place(0, 1);
        var right = ground.place(1, 0);
        assertThat(ahead.x() - 10).isCloseTo(aheadX, within(1e-9));
        assertThat(ahead.z() - 20).isCloseTo(aheadZ, within(1e-9));
        assertThat(right.x() - 10).isCloseTo(rightX, within(1e-9));
        assertThat(right.z() - 20).isCloseTo(rightZ, within(1e-9));
        assertThat(ahead.y()).isEqualTo(64);
    }

    @ParameterizedTest
    @CsvSource({"0, 8, 10, 28", "90, -8, 18, 20", "0, -8, 10, 12"})
    void a_step_moves_the_ground_along_its_facing(double facing, double distance, double x, double z) {
        var moved = new Ground(new Point(10, 64, 20), facing).step(distance);
        assertThat(moved.at().x()).isCloseTo(x, within(1e-9));
        assertThat(moved.at().z()).isCloseTo(z, within(1e-9));
        assertThat(moved.facing()).isEqualTo(facing);
    }
}
