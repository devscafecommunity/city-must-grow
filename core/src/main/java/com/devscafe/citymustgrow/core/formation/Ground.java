package com.devscafe.citymustgrow.core.formation;

import java.util.Objects;

/**
 * A place and the way one faces on it: where a player stood and looked when they gave an order, or
 * where a formation holds. {@code facing} is Minecraft's yaw, in degrees: 0 looks south (+z), 90 west
 * (-x); turning by a positive angle turns to the right.
 *
 * @param at     where
 * @param facing which way, in degrees
 */
public record Ground(Point at, double facing) {

    public Ground {
        Objects.requireNonNull(at, "at");
    }

    /** The place {@code right} blocks to the right and {@code forward} blocks ahead of this one. */
    public Point place(double right, double forward) {
        double yaw = StrictMath.toRadians(facing);
        double sin = StrictMath.sin(yaw);
        double cos = StrictMath.cos(yaw);
        return new Point(at.x() - right * cos - forward * sin, at.y(), at.z() - right * sin + forward * cos);
    }

    /** The same facing, {@code distance} blocks ahead (behind when negative). */
    public Ground step(double distance) {
        return new Ground(place(0, distance), facing);
    }
}
