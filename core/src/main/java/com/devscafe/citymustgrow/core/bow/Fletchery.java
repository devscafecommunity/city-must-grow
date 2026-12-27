package com.devscafe.citymustgrow.core.bow;

import com.devscafe.citymustgrow.core.weapon.Quality;
import java.util.Objects;

/**
 * What a bow is made of (decision arco-e-flecheiro, sections 2 and 8): a stave of a wood and a
 * string, each played against a quality — the same three-axis shape as a weapon's family, material
 * and quality (decision forja-e-armas §2), only with no parts to pick: the wood and the string say
 * the whole bow outright.
 */
public final class Fletchery {

    private Fletchery() {
    }

    /** The bow's shape alone: its stave, with a common string and a common hand (phase 1, still the base item's own). */
    public static BowStats combine(BowWood wood) {
        Objects.requireNonNull(wood, "wood");
        return new BowStats(wood.power(), wood.drawTicks(), wood.durability());
    }

    /**
     * The bow a stave, a string and a quality come to: the string's own number scales the stave's
     * power and durability; the quality scales all three, the same way it scales a weapon's damage,
     * speed and durability. A faster quality shortens the draw instead of hastening the shot itself,
     * since a bow's "speed" is how soon it is ready, not how hard it already hit.
     */
    public static BowStats combine(BowWood wood, BowString string, Quality quality) {
        Objects.requireNonNull(wood, "wood");
        Objects.requireNonNull(string, "string");
        Objects.requireNonNull(quality, "quality");
        float power = (float) (wood.power() * string.power() * quality.damage());
        int drawTicks = Math.max(1, (int) Math.round(wood.drawTicks() / quality.speed()));
        int durability = Math.max(1, (int) Math.round(wood.durability() * string.durability() * quality.durability()));
        return new BowStats(power, drawTicks, durability);
    }
}
