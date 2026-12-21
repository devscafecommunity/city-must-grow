package com.devscafe.citymustgrow.common.forge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The stack component {@code citymustgrow:heat}: the game time at which the metal is cold again
 * ({@link com.devscafe.citymustgrow.core.weapon.Heat}), and the band it was last seen in, which is
 * what a tooltip and the icon's colour show (a client has the stack, not the server's clock).
 */
public record HeatMark(long coldAt, String band) {

    public static final Codec<HeatMark> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("cold_at").forGetter(HeatMark::coldAt),
            Codec.STRING.optionalFieldOf("band", "cold").forGetter(HeatMark::band)
    ).apply(instance, HeatMark::new));
}
