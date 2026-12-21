package com.devscafe.citymustgrow.core.party;

import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.tavern.Companion;
import java.util.EnumMap;
import java.util.Optional;

/**
 * How a companion grows (decision mestre-da-caravana §4), kept modest: experience from the fights
 * the party wins and the days it serves makes levels, each level {@link #STEP} more than the last
 * (60, 180, 360...) up to {@link #MAX_LEVEL}; each level gained is a point to raise one of their
 * skills by one, never past {@link Companion#MAX_SKILL}. A level is a point of health more, and
 * every point of Combat two percent more to each blow.
 */
public final class Growth {

    /** The highest level a companion reaches. */
    public static final int MAX_LEVEL = 10;
    /** Level {@code L} asks {@code STEP × L} experience more than level {@code L − 1}. */
    public static final long STEP = 60;
    /** Each point of Combat adds this much to a blow, in percent. */
    private static final int ATTACK_PER_COMBAT = 2;

    private Growth() {
    }

    /** The experience a companion needs to be of {@code level}. */
    public static long xpFor(int level) {
        long reached = Math.clamp(level, 1, MAX_LEVEL);
        return STEP * (reached - 1) * reached / 2;
    }

    /** The level {@code xp} makes. */
    public static int levelOf(long xp) {
        int level = 1;
        while (level < MAX_LEVEL && xp >= xpFor(level + 1)) {
            level++;
        }
        return level;
    }

    /** {@code progress} with {@code xp} more: a point for every level it makes; nothing for none. */
    public static Progress gain(Progress progress, long xp) {
        if (xp <= 0) {
            return progress;
        }
        long total = progress.xp() + xp;
        int level = Math.max(progress.level(), levelOf(total));
        return new Progress(total, level, progress.points() + level - progress.level(), progress.learned());
    }

    /** {@code companion}'s level in {@code skill}, theirs and what they bought. */
    public static int skill(Companion companion, Progress progress, Skill skill) {
        return companion.skill(skill) + progress.learned(skill);
    }

    /** A point spent on {@code skill}; empty if there is none to spend or the skill is at its most. */
    public static Optional<Progress> spend(Progress progress, Companion companion, Skill skill) {
        if (progress.points() <= 0 || skill(companion, progress, skill) >= Companion.MAX_SKILL) {
            return Optional.empty();
        }
        var learned = new EnumMap<Skill, Integer>(Skill.class);
        learned.putAll(progress.learned());
        learned.merge(skill, 1, Integer::sum);
        return Optional.of(new Progress(progress.xp(), progress.level(), progress.points() - 1, learned));
    }

    /** The health a companion of {@code level} has over their troop's. */
    public static int healthBonus(int level) {
        return Math.max(0, level - 1);
    }

    /** How much harder a companion of {@code combat} hits, in percent. */
    public static int attackPercent(int combat) {
        return ATTACK_PER_COMBAT * Math.max(0, combat);
    }
}
