package com.devscafe.citymustgrow.core.progression;

import java.util.List;
import java.util.Objects;

/**
 * One perk (decision ficha-do-jogador §4): its id, the skill and tier it belongs to, and what it
 * changes. Two perks of a skill's tier are a pair: a player takes one or the other.
 */
public record Perk(String id, Skill skill, int tier, List<Modifier> modifiers) {

    /** A change a perk makes: {@code value} of {@code effect}, in the effect's unit. */
    public record Modifier(Effect effect, int value) {

        public Modifier {
            Objects.requireNonNull(effect, "effect");
        }
    }

    public Perk {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(skill, "skill");
        modifiers = List.copyOf(modifiers);
    }

    /** What it gives of {@code effect}; 0 if nothing. */
    public int value(Effect effect) {
        return modifiers.stream().filter(modifier -> modifier.effect() == effect).mapToInt(Modifier::value).sum();
    }
}
