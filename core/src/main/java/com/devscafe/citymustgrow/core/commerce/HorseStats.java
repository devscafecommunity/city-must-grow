package com.devscafe.citymustgrow.core.commerce;

/**
 * A horse's numbers as vanilla keeps them: movement speed (blocks a tick, a fraction), jump strength
 * and health points.
 */
public record HorseStats(double speed, double jump, double health) {

    public HorseStats {
        if (!(speed > 0) || !(jump > 0) || !(health > 0)) {
            throw new IllegalArgumentException("a horse has speed, jump and health: " + speed + ", " + jump + ", " + health);
        }
    }

    /** How good the horse is for its grade, from 0 (its worst) to 1 (its best): speed counts double. */
    public double quality(HorseGrade grade) {
        return (2 * grade.speed().fraction(speed) + grade.jump().fraction(jump) + grade.health().fraction(health)) / 4;
    }

    /** Whether every number falls within the grade's bounds. */
    public boolean within(HorseGrade grade) {
        return grade.speed().holds(speed) && grade.jump().holds(jump) && grade.health().holds(health);
    }

    /** Speed in blocks a second, as a rider reads it (vanilla's attribute is about 43 times smaller). */
    public double blocksPerSecond() {
        return speed * HorseDealing.BLOCKS_PER_SECOND_PER_SPEED;
    }

    /** How high it jumps, in blocks (vanilla's own fit of the jump strength). */
    public double jumpBlocks() {
        return -0.1817584952 * jump * jump * jump + 3.689713992 * jump * jump + 2.128599134 * jump - 0.343930367;
    }
}
