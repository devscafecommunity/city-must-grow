package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Temporary decisions a village has taken (by its rules): job weight multipliers that last
 * until a given day, and when each rule last fired (for cooldowns).
 */
public final class Policies {

    /** A job weight multiplier active until {@code expiresOnDay} (exclusive). */
    public record JobModifier(double factor, long expiresOnDay) {
    }

    private final TreeMap<ResourceId, JobModifier> jobModifiers = new TreeMap<>();
    private final TreeMap<ResourceId, Long> lastFired = new TreeMap<>();

    public void setJobModifier(ResourceId job, double factor, long expiresOnDay) {
        jobModifiers.put(job, new JobModifier(factor, expiresOnDay));
    }

    public double jobWeightFactor(ResourceId job, long day) {
        var modifier = jobModifiers.get(job);
        return modifier != null && day < modifier.expiresOnDay() ? modifier.factor() : 1.0;
    }

    public void expire(long day) {
        jobModifiers.values().removeIf(modifier -> modifier.expiresOnDay() <= day);
    }

    /** {@code true} if {@code rule} never fired or its cooldown has elapsed by {@code day}. */
    public boolean isReady(ResourceId rule, long day, int cooldownDays) {
        var last = lastFired.get(rule);
        return last == null || day - last >= cooldownDays;
    }

    public void recordFired(ResourceId rule, long day) {
        lastFired.put(rule, day);
    }

    public NavigableMap<ResourceId, JobModifier> jobModifiers() {
        return Collections.unmodifiableNavigableMap(new TreeMap<>(jobModifiers));
    }

    public NavigableMap<ResourceId, Long> lastFired() {
        return Collections.unmodifiableNavigableMap(new TreeMap<>(lastFired));
    }

    void restore(NavigableMap<ResourceId, JobModifier> modifiers, NavigableMap<ResourceId, Long> fired) {
        jobModifiers.putAll(modifiers);
        lastFired.putAll(fired);
    }
}
