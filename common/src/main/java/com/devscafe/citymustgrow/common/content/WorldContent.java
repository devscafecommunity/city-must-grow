package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import java.util.List;
import java.util.Map;

/** Everything data packs define for the simulation: the economy and the rule book. */
public record WorldContent(Economy economy, RuleBook rules) {

    /** No jobs, no food, no rules: what a server has before data packs are loaded. */
    public static WorldContent empty(int nutritionPerVillager) {
        return new WorldContent(new Economy(List.of(), new Diet(Map.of(), nutritionPerVillager)), RuleBook.empty());
    }
}
