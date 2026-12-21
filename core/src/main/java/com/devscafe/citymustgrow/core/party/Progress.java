package com.devscafe.citymustgrow.core.party;

import com.devscafe.citymustgrow.core.progression.Skill;
import java.util.EnumMap;
import java.util.Map;

/**
 * How far one of the retinue has come (decision mestre-da-caravana §4): the experience gained in
 * fights and days served, and for a companion the level it makes, the points not yet spent and the
 * skill levels bought with them (over their own, {@code Companion#skills}). A mercenary's experience
 * is what their troop asks before a promotion.
 *
 * @param xp      experience gained since they joined (less what a promotion took)
 * @param level   a companion's level, 1 to {@link Growth#MAX_LEVEL}
 * @param points  levels gained and not yet spent
 * @param learned skill levels bought with points
 */
public record Progress(long xp, int level, int points, Map<Skill, Integer> learned) {

    /** Just joined. */
    public static final Progress NEW = new Progress(0, 1, 0, Map.of());

    public Progress {
        if (xp < 0 || level < 1 || level > Growth.MAX_LEVEL || points < 0) {
            throw new IllegalArgumentException("not a progress: xp " + xp + " level " + level + " points " + points);
        }
        var copy = new EnumMap<Skill, Integer>(Skill.class);
        learned.forEach((skill, levels) -> {
            if (levels < 0) {
                throw new IllegalArgumentException("negative levels learned in " + skill);
            }
            if (levels > 0) {
                copy.put(skill, levels);
            }
        });
        learned = java.util.Collections.unmodifiableMap(copy);
    }

    /** The levels bought in {@code skill}. */
    public int learned(Skill skill) {
        return learned.getOrDefault(skill, 0);
    }
}
