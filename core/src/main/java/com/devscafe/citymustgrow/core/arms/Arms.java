package com.devscafe.citymustgrow.core.arms;

import com.devscafe.citymustgrow.core.progression.XpCurve;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One player's weapon proficiencies (decision armas-e-maos §4): the experience of each, kept in
 * hundredths, on the same curve as the sheet's skills. Immutable: practising gives a new one.
 */
public record Arms(Map<Proficiency, Long> centiXp) {

    public static final Arms NEW = new Arms(Map.of());
    private static final long CENTI = 100;

    /** The proficiencies after some practice, and those that rose a level by it. */
    public record Practised(Arms arms, List<Proficiency> raised) {
    }

    public Arms {
        var copy = new EnumMap<Proficiency, Long>(Proficiency.class);
        centiXp.forEach((proficiency, xp) -> {
            if (xp != 0) {
                copy.put(proficiency, xp);
            }
        });
        centiXp = Collections.unmodifiableMap(copy);
    }

    public long xp(Proficiency proficiency) {
        return centiXp.getOrDefault(proficiency, 0L) / CENTI;
    }

    public int level(Proficiency proficiency) {
        return XpCurve.level(xp(proficiency));
    }

    public XpCurve.Progress progress(Proficiency proficiency) {
        return XpCurve.progress(xp(proficiency));
    }

    /** {@code units} of {@code drilling} done with a weapon of {@code proficiency}. */
    public Practised practise(Proficiency proficiency, Drilling drilling, long units) {
        if (units <= 0) {
            return new Practised(this, List.of());
        }
        var xp = new EnumMap<Proficiency, Long>(Proficiency.class);
        xp.putAll(centiXp);
        xp.merge(proficiency, units * drilling.hundredths(), Long::sum);
        var after = new Arms(xp);
        return new Practised(after, after.level(proficiency) > level(proficiency) ? List.of(proficiency) : List.of());
    }

    /** What {@code effect} is worth with a weapon of {@code proficiency} at this player's level. */
    public int value(Proficiency proficiency, ArmsEffect effect) {
        return Drill.value(proficiency, effect, level(proficiency));
    }

    /** Every effect of {@code stance}: the gains of what it drills, and the encumbrance's cost; zeros left out. */
    public Map<ArmsEffect, Integer> effects(Stance stance) {
        var effects = new EnumMap<ArmsEffect, Integer>(ArmsEffect.class);
        stance.drilled().forEach(proficiency -> Drill.gains(proficiency)
                .forEach(gain -> effects.merge(gain.effect(), gain.at(level(proficiency)), Integer::sum)));
        if (stance.encumbered()) {
            Drill.ENCUMBERED.forEach((effect, value) -> effects.merge(effect, value, Integer::sum));
        }
        effects.values().removeIf(value -> value == 0);
        return Collections.unmodifiableMap(effects);
    }
}
