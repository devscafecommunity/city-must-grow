package com.devscafe.citymustgrow.core.bow;

/** What a bow does, once made: its power, how long it takes to draw, and its uses. */
public record BowStats(float power, int drawTicks, int durability) {
}
