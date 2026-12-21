package com.devscafe.citymustgrow.core.power;

/**
 * What a target carries that is worth taking (decision bandidos-e-desvantagem §2.4), and the
 * temptation it is to those who would take it.
 *
 * @param emeralds  emeralds (a block counts nine)
 * @param gems      diamonds
 * @param netherite netherite ingots (and what is made of them, an ingot each)
 * @param enchanted enchanted things: weapons, armour, tools, books
 * @param rare      rare or epic things
 * @param reading   the book being read: a scholar's prize
 */
public record Valuables(int emeralds, int gems, int netherite, int enchanted, int rare, int reading) {

    /** Nothing worth taking. */
    public static final Valuables NONE = new Valuables(0, 0, 0, 0, 0, 0);
    /** Temptation never takes on more than this much disadvantage: a group up to twice as strong. */
    public static final double TEMPTATION_CAP = 1.0;
    /** The worth that tempts by half a point. */
    static final double TEMPTING = 64;

    public Valuables {
        if (emeralds < 0 || gems < 0 || netherite < 0 || enchanted < 0 || rare < 0 || reading < 0) {
            throw new IllegalArgumentException("nobody carries less than nothing");
        }
    }

    /** What it is all worth, in emeralds. */
    public long worth() {
        return emeralds + 4L * gems + 16L * netherite + 12L * enchanted + 16L * rare + 8L * reading;
    }

    /**
     * How much disadvantage the takers will brave for it: {@code log2(1 + worth / 64) / 2}, at most
     * {@link #TEMPTATION_CAP}. 64 emeralds' worth tempt by a half, 192 by one.
     */
    public double temptation() {
        return Math.min(TEMPTATION_CAP, Math.log1p(worth() / TEMPTING) / Math.log(2) / 2);
    }

    /** These and {@code other} together. */
    public Valuables plus(Valuables other) {
        return new Valuables(emeralds + other.emeralds, gems + other.gems, netherite + other.netherite,
                enchanted + other.enchanted, rare + other.rare, reading + other.reading);
    }
}
