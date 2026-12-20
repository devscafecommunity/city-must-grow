package com.devscafe.citymustgrow.core.arms;

import java.util.Objects;
import java.util.Optional;

/**
 * One of the mod's weapons (decision armas-e-maos §2): its kind, how it is held, its damage and
 * speed as the game shows them (total damage, attacks a second), its reach, whether it stabs, how
 * long a blow of it knocks a shield down, and what it does as a shield.
 */
public record Weapon(String id, Proficiency proficiency, Grip grip, float damage, float speed, float reach, float minReach,
                     boolean stab, float disablesShield, Optional<Shield> shield) {

    /** A bare hand's damage and attack speed, the base the item's modifiers add to. */
    public static final float HAND_DAMAGE = 1f;
    public static final float HAND_SPEED = 4f;
    /** A player's own reach. */
    public static final float HAND_REACH = 3f;

    /**
     * What a shield does: seconds to raise it, the angle it covers either side, the share of the
     * damage it stops, the armor it adds and the speed it costs (percent) in the off hand.
     */
    public record Shield(float delay, float angle, float blocked, int armor, int speedPercent) {
    }

    public Weapon {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(proficiency, "proficiency");
        Objects.requireNonNull(grip, "grip");
        Objects.requireNonNull(shield, "shield");
    }

    /** A melee weapon. */
    static Weapon melee(String id, Proficiency proficiency, Grip grip, float damage, float speed, float reach, float minReach,
                        boolean stab, float disablesShield) {
        return new Weapon(id, proficiency, grip, damage, speed, reach, minReach, stab, disablesShield, Optional.empty());
    }

    static Weapon shield(String id, Shield shield) {
        return new Weapon(id, Proficiency.SHIELD, Grip.SHIELD, 0, 0, HAND_REACH, 0, false, 0, Optional.of(shield));
    }

    static Weapon ranged(String id, Proficiency proficiency, float damage) {
        return new Weapon(id, proficiency, Grip.RANGED, damage, 0, HAND_REACH, 0, false, 0, Optional.empty());
    }

    /** What the item adds to a bare hand's damage. */
    public float damageModifier() {
        return damage - HAND_DAMAGE;
    }

    /** What the item adds to a bare hand's attack speed. */
    public float speedModifier() {
        return speed - HAND_SPEED;
    }

    /** Whether it strikes as far as a hand does (no reach of its own). */
    public boolean reachesLikeAHand() {
        return reach == HAND_REACH && minReach == 0;
    }

    /** Whether it is swung or stabbed in melee. */
    public boolean melee() {
        return grip == Grip.ONE_HAND || grip == Grip.TWO_HANDS;
    }
}
