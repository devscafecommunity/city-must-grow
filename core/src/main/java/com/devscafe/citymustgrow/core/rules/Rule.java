package com.devscafe.citymustgrow.core.rules;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Objects;

/**
 * "When {@code when} holds, do {@code actions}", at most once every {@code cooldownDays} days.
 * Rules with a higher {@code priority} are applied later, so they win conflicts.
 */
public record Rule(ResourceId id, Condition when, List<RuleAction> actions, int priority, int cooldownDays) {

    public Rule {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(when, "when");
        actions = List.copyOf(actions);
        if (cooldownDays < 0) {
            throw new IllegalArgumentException("cooldown must be >= 0: " + cooldownDays);
        }
    }
}
