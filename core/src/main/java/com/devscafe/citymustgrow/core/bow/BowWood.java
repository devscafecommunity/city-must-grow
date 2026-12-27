package com.devscafe.citymustgrow.core.bow;

/**
 * A bow stave's wood (decision arco-e-flecheiro, section 2): how fast an arrow leaves it at full
 * draw, how long a full draw takes, and how many shots it takes before it breaks. Phase 1 hands
 * these numbers straight from the wood (no string yet, see {@link Fletchery}); real bow strings
 * join the recipe with the fletching bench (phase 2).
 *
 * @param power     the arrow's speed at full draw (the vanilla bow's own is 3)
 * @param drawTicks ticks a full draw takes (the vanilla bow's own is 20)
 * @param durability uses before it breaks
 */
public record BowWood(String id, float power, int drawTicks, int durability) {

    public BowWood {
        if (power <= 0) {
            throw new IllegalArgumentException("bow wood " + id + " has no power");
        }
        if (drawTicks <= 0) {
            throw new IllegalArgumentException("bow wood " + id + " has no draw");
        }
        if (durability <= 0) {
            throw new IllegalArgumentException("bow wood " + id + " has no durability");
        }
    }
}
