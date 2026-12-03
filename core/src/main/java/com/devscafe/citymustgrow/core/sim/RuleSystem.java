package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import com.devscafe.citymustgrow.core.rules.VillageMetrics;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * First system of the day: drops expired policies, then evaluates every rule (in book order)
 * against this morning's metrics and applies the ones that match and are off cooldown.
 */
public record RuleSystem(RuleBook book, Diet diet) implements SimulationSystem {

    @Override
    public void simulateDay(Village village, DayContext context) {
        long day = context.day();
        var policies = village.policies();
        policies.expire(day);
        var metrics = VillageMetrics.of(village, diet);
        book.rules().stream()
                .filter(rule -> policies.isReady(rule.id(), day, rule.cooldownDays()))
                .filter(rule -> rule.when().test(metrics))
                .forEach(rule -> {
                    rule.actions().forEach(action -> action.apply(village, day));
                    policies.recordFired(rule.id(), day);
                });
    }
}
