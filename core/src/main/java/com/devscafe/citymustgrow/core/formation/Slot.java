package com.devscafe.citymustgrow.core.formation;

/**
 * One man's place in a formation, in its own frame: blocks to the right of the front's middle,
 * blocks ahead of it (never positive: the front rank stands at 0, the rest behind), and how far he
 * turns from the formation's facing (a circle faces outwards), in degrees.
 */
public record Slot(double right, double forward, double turn) {
}
