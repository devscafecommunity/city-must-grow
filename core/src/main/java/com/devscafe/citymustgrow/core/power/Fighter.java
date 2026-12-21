package com.devscafe.citymustgrow.core.power;

/**
 * One who fights, whatever they are (a player, a soldier, a bandit, a monster): only what counts in
 * a fight (decision bandidos-e-desvantagem §2.1).
 *
 * @param health what they have left now (a wounded fighter counts as wounded)
 * @param armor  armour points, as vanilla counts them (4 in a hundred of every blow saved a point)
 * @param attack what one blow of theirs takes
 * @param skill  how much better than their kit they fight: 1 for none
 */
public record Fighter(double health, double armor, double attack, double skill) {

    /** Armour never saves more than this share of a blow. */
    public static final double MOST_SAVED = 0.8;
    /** Each armour point saves one twenty-fifth of a blow (vanilla's 4 %). */
    public static final double ARMOR_POINTS = 25;

    public Fighter {
        for (double value : new double[] {health, armor, attack, skill}) {
            if (!(value >= 0) || Double.isInfinite(value)) {
                throw new IllegalArgumentException("a fighter is made of finite, non-negative numbers: " + health + ", "
                        + armor + ", " + attack + ", " + skill);
            }
        }
    }

    /** The blows they take before falling, counted in blows of one: their health past their armour. */
    public double effectiveHealth() {
        return health / (1 - Math.min(MOST_SAVED, armor / ARMOR_POINTS));
    }

    /**
     * Their might: the geometric mean of what they take and what they deal, times their skill.
     * Doubling only one of the two does not double it.
     */
    public double might() {
        return Math.sqrt(effectiveHealth() * attack) * skill;
    }
}
