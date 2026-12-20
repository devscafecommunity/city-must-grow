package com.devscafe.citymustgrow.core.formation;

/**
 * A place in the world, in blocks. The layout is flat: {@code y} is carried along, never changed
 * (the adapter finds the ground under each post).
 */
public record Point(double x, double y, double z) {
}
