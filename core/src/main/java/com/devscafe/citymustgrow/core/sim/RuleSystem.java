package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import com.devscafe.citymustgrow.core.rules.VillageMetrics;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Policies;
import com.devscafe.citymustgrow.core.village.Policies.JobModifier;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Map;

/**
 * First system of the day: drops expired policies, then evaluates every rule (in book order)
 * against this morning's metrics and applies the ones that match and are off cooldown. A job
 * modifier still active this morning is not reversed by a rule pushing the other way (hysteresis).
 */
public record RuleSystem(RuleBook book, Diet diet) implements SimulationSystem {

    @Override
    public void simulateDay(Village village, DayContext context) {
        long day = context.day();
        var policies = village.policies();
        policies.expire(day);
        var metrics = VillageMetrics.of(village, diet);
        var holding = policies.jobModifiers();
        book.rules().stream()
                .filter(rule -> policies.isReady(rule.id(), day, rule.cooldownDays()))
                .filter(rule -> rule.when().test(metrics))
                .forEach(rule -> {
                    rule.actions().forEach(action -> action.apply(village, day));
                    policies.recordFired(rule.id(), day);
                });
        holdOppositeModifiers(policies, holding, day);
    }

    /**
     * Hysteresis: a modifier still active this morning holds for its whole duration. If today's rules
     * ended up pushing a job the opposite way (boost against cut), the held one stays; two rules
     * cannot flip a job back and forth day after day. Rules still run once a day against this
     * morning's metrics, so they never trigger each other (depth one) and the order is fixed.
     */
    private static void holdOppositeModifiers(Policies policies, Map<ResourceId, JobModifier> holding, long day) {
        holding.forEach((job, held) -> {
            double now = policies.jobWeightFactor(job, day);
            if ((held.factor() - 1) * (now - 1) < 0) {
                policies.setJobModifier(job, held.factor(), held.expiresOnDay());
            }
        });
    }
}
