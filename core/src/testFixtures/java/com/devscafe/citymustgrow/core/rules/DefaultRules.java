package com.devscafe.citymustgrow.core.rules;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import java.util.List;

/**
 * Built-in rules, written in the rule language itself. They move to data packs next; the text
 * form below is exactly what a data pack will contain.
 */
public final class DefaultRules {

    private DefaultRules() {
    }

    public static RuleBook book() {
        return RuleBook.of(List.of(
                rule("famine", "food_days < 2", 10, 1,
                        new AdjustJobWeight(DefaultEconomy.FARMER, 3.0, 2)),
                rule("food_reserve_low", "food_days < 5 and not food_days < 2", 5, 1,
                        new AdjustJobWeight(DefaultEconomy.FARMER, 1.5, 2)),
                rule("wood_surplus", "stock.minecraft:oak_log > population * 64", 0, 3,
                        new AdjustJobWeight(DefaultEconomy.WOODCUTTER, 0.25, 3)),
                rule("stone_surplus", "stock.minecraft:cobblestone > population * 128", 0, 3,
                        new AdjustJobWeight(DefaultEconomy.MINER, 0.25, 3))),
                VillageMetrics::isKnown);
    }

    private static Rule rule(String name, String when, int priority, int cooldownDays, RuleAction... actions) {
        return new Rule(ResourceId.of("citymustgrow", name), RuleParser.condition(when), List.of(actions),
                priority, cooldownDays);
    }
}
