package com.devscafe.citymustgrow.core.bow;

import java.util.Objects;

/**
 * What a bow is made of, today (decision arco-e-flecheiro, section 2, phase 1): a stave of a wood.
 * A fletcher's bench will add the string and a quality to this combination in phase 2; until then
 * the stave alone decides the bow.
 */
public final class Fletchery {

    private Fletchery() {
    }

    public static BowStats combine(BowWood wood) {
        Objects.requireNonNull(wood, "wood");
        return new BowStats(wood.power(), wood.drawTicks(), wood.durability());
    }
}
