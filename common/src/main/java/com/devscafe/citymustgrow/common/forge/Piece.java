package com.devscafe.citymustgrow.common.forge;

import com.devscafe.citymustgrow.core.weapon.Forging;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;

/**
 * What a piece of metal on its way is: the stack component {@code citymustgrow:piece} of a bloom, a
 * workpiece and a finished part alike.
 *
 * @param part     the part it is (a part item) or is being hammered into (a workpiece); empty until chosen
 * @param material the weapon material it is of; empty for a part of wood and leather
 * @param quality  the quality it has come to so far
 * @param metal    units of metal in it (blooms or ingots welded together)
 */
public record Piece(String part, String material, String quality, int metal, int hotBlows, int coldBlows, String quench,
                    int grinding) {

    public static final Codec<Piece> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("part", "").forGetter(Piece::part),
            Codec.STRING.optionalFieldOf("material", "").forGetter(Piece::material),
            Codec.STRING.optionalFieldOf("quality", "common").forGetter(Piece::quality),
            Codec.INT.optionalFieldOf("metal", 1).forGetter(Piece::metal),
            Codec.INT.optionalFieldOf("hot_blows", 0).forGetter(Piece::hotBlows),
            Codec.INT.optionalFieldOf("cold_blows", 0).forGetter(Piece::coldBlows),
            Codec.STRING.optionalFieldOf("quench", "none").forGetter(Piece::quench),
            Codec.INT.optionalFieldOf("grinding", 0).forGetter(Piece::grinding)
    ).apply(instance, Piece::new));

    /** Raw metal of {@code material}: nothing done to it yet. */
    public static Piece raw(String material, int metal) {
        return new Piece("", material, "common", metal, 0, 0, "none", 0);
    }

    /** A part as it comes from a recipe or the creative tab: plainly made. */
    public static Piece plain(String part, String material) {
        return new Piece(part, material, "common", 1, 0, 0, "none", 0);
    }

    public Forging.Work work() {
        Forging.Quench how;
        try {
            how = Forging.Quench.valueOf(quench.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            how = Forging.Quench.NONE;
        }
        return new Forging.Work(hotBlows, coldBlows, how, grinding);
    }

    public Piece with(Forging.Work work, String newQuality) {
        return new Piece(part, material, newQuality, metal, work.hotBlows(), work.coldBlows(), work.quench().key(), work.grinding());
    }

    public Piece aiming(String template) {
        return new Piece(template, material, quality, metal, hotBlows, coldBlows, quench, grinding);
    }

    public Piece welded(int more) {
        return new Piece(part, material, quality, metal + more, hotBlows, coldBlows, quench, grinding);
    }
}
