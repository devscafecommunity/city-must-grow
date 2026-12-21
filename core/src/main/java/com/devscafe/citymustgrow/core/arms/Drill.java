package com.devscafe.citymustgrow.core.arms;

import java.util.List;
import java.util.Map;

/**
 * What each proficiency gives by level (decision armas-e-maos §4): a value at level 0 plus a step a
 * level, both in hundredths of the effect's unit, rounded down. Heavy weapons start below zero.
 */
public final class Drill {

    /** One line of the table. */
    public record Gain(Proficiency proficiency, ArmsEffect effect, int atZero, int perLevel) {

        /** The value at {@code level}, in the effect's unit. */
        public int at(int level) {
            return Math.floorDiv(atZero + perLevel * level, HUNDREDTHS);
        }
    }

    private static final int HUNDREDTHS = 100;

    static final List<Gain> TABLE = List.of(
            new Gain(Proficiency.ONE_HANDED, ArmsEffect.ATTACK_SPEED, 0, 50),
            new Gain(Proficiency.ONE_HANDED, ArmsEffect.MELEE_DAMAGE, 0, 50),
            new Gain(Proficiency.ONE_HANDED, ArmsEffect.OFF_HAND_SHARE, 4_000, 150),
            new Gain(Proficiency.TWO_HANDED, ArmsEffect.ATTACK_SPEED, -1_000, 100),
            new Gain(Proficiency.TWO_HANDED, ArmsEffect.MELEE_DAMAGE, 0, 75),
            new Gain(Proficiency.POLEARM, ArmsEffect.ATTACK_SPEED, -1_000, 100),
            new Gain(Proficiency.POLEARM, ArmsEffect.MELEE_DAMAGE, 0, 50),
            new Gain(Proficiency.POLEARM, ArmsEffect.KNOCKBACK_RESISTANCE, 0, 100),
            new Gain(Proficiency.SHIELD, ArmsEffect.ARMOR, 0, 15),
            new Gain(Proficiency.SHIELD, ArmsEffect.KNOCKBACK_RESISTANCE, 0, 150),
            new Gain(Proficiency.BOW, ArmsEffect.PROJECTILE_SPEED, 0, 75),
            new Gain(Proficiency.CROSSBOW, ArmsEffect.PROJECTILE_SPEED, 0, 50),
            new Gain(Proficiency.THROWING, ArmsEffect.PROJECTILE_SPEED, 0, 100));

    /** What a two-handed weapon with something in the off hand loses, on top of its gains. */
    public static final Map<ArmsEffect, Integer> ENCUMBERED = Map.of(ArmsEffect.ATTACK_SPEED, -30, ArmsEffect.MELEE_DAMAGE, -20);

    private Drill() {
    }

    /** The lines of {@code proficiency}, in the table's order. */
    public static List<Gain> gains(Proficiency proficiency) {
        return TABLE.stream().filter(gain -> gain.proficiency() == proficiency).toList();
    }

    /** What {@code effect} is worth for {@code proficiency} at {@code level}; 0 if it gives none. */
    public static int value(Proficiency proficiency, ArmsEffect effect, int level) {
        return gains(proficiency).stream().filter(gain -> gain.effect() == effect).mapToInt(gain -> gain.at(level)).sum();
    }
}
