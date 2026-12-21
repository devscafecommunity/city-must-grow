package com.devscafe.citymustgrow.client.tavern;

import com.devscafe.citymustgrow.protocol.TavernView;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The words of the tavern's screen (decision tavernas-e-mercenarios §8): lang keys and how lists are joined. */
public final class TavernWords {

    static final String SEPARATOR = " \u00b7 ";

    private TavernWords() {
    }

    /** Why a hire may not be had now: {@code citymustgrow.tavern.verdict.<verdict>}. */
    public static Component why(TavernView.Verdict verdict) {
        return Component.translatable(key(verdict));
    }

    /** The lang key of a verdict. */
    public static String key(TavernView.Verdict verdict) {
        return "citymustgrow.tavern.verdict." + verdict.name().toLowerCase(Locale.ROOT);
    }

    /** "Combat 10 · Riding 3", by the sheet's names of the skills. */
    public static Component skills(List<TavernView.Skill> skills) {
        MutableComponent line = Component.empty();
        for (int i = 0; i < skills.size(); i++) {
            var skill = skills.get(i);
            line.append(i == 0 ? "" : SEPARATOR).append(Component.translatable("citymustgrow.tavern.skill",
                    Component.translatable("citymustgrow.sheet.skill." + skill.skill()), skill.level()));
        }
        return line;
    }

    /** Their ways, and whom they like and cannot stand: what is there of it. */
    public static Component ways(TavernView.Hero hero) {
        MutableComponent line = Component.empty();
        line.append(joined(hero.traits().stream().<Component>map(trait ->
                Component.translatable("citymustgrow.companion.trait." + trait)).toList()));
        if (!hero.likes().isEmpty()) {
            line.append(SEPARATOR).append(Component.translatable("citymustgrow.tavern.likes", String.join(", ", hero.likes())));
        }
        if (!hero.dislikes().isEmpty()) {
            line.append(SEPARATOR).append(Component.translatable("citymustgrow.tavern.dislikes", String.join(", ", hero.dislikes())));
        }
        return line;
    }

    private static Component joined(List<Component> parts) {
        MutableComponent line = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            line.append(i == 0 ? Component.empty() : Component.literal(", ")).append(parts.get(i));
        }
        return line;
    }
}
