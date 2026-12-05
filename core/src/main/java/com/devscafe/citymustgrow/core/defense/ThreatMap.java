package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.kernel.Ordered;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The hostiles a village knows about. A threat is known once its news reaches a guard and stays
 * known at its last reported position, so guards keep hunting it after the villagers lose sight;
 * it is forgotten when it dies or leaves the watched area, or when nobody reports it for a while.
 */
public final class ThreatMap {

    private final long memoryTicks;
    private final TreeMap<UUID, Threat> threats = new TreeMap<>();

    public ThreatMap(long memoryTicks) {
        this.memoryTicks = memoryTicks;
    }

    /**
     * @param watched  every hostile in the watched area right now
     * @param reported the hostiles reported to the guards this step
     */
    public void update(List<Actor> watched, List<Actor> reported, long now) {
        reported.forEach(hostile -> threats.put(hostile.id(), new Threat(hostile.id(), hostile.position(), now)));
        Set<UUID> present = watched.stream().map(Actor::id).collect(Ordered.toSet());
        threats.values().removeIf(threat -> !present.contains(threat.id()) || now - threat.lastReported() > memoryTicks);
    }

    /** Known threats, by id. */
    public List<Threat> known() {
        return List.copyOf(threats.values());
    }
}
