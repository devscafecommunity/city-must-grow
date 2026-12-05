package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * What one gathering worker (woodcutter, farmer) does, one step at a time: find the nearest
 * worksite, walk to it, work it until done, move on to the next one, and carry the load home when
 * it is full or nothing is left to do.
 *
 * <p>Pure state machine over a {@link WorkSource} and the {@link WorkerBody} port; the adapter
 * calls {@link #step()} at a fixed rate. Walking has a timeout, so a blocked villager never hangs:
 * a worksite it cannot reach is avoided for a while together with everything within three blocks
 * of it (so an unreachable patch does not hide reachable work behind it), and a load that cannot
 * be carried home is delivered anyway.
 */
public final class GatheringTask implements WorkerTask {

    public enum Phase { SEARCHING, WALKING, WORKING, RETURNING }

    /** Tunables, in blocks and steps. */
    public record Settings(int searchRadius, double reach, int carryCapacity, int walkTimeoutSteps,
                           int searchCooldownSteps, double homeRadius, int avoidUnreachableSteps) {

        public static Settings forTrees() {
            return new Settings(32, 3.5, 16, 40, 5, 4.0, 600);
        }

        /**
         * Reach 2.5: a crop cannot be stood on, so the worker is sent next to it and vanilla walking
         * stops within one block of that spot; anything shorter misses workers that did arrive.
         */
        public static Settings forCrops() {
            return new Settings(32, 2.5, 16, 40, 5, 4.0, 600);
        }

        /** Reach 3: rock faces up to two blocks above the worker's feet. Stone comes in stacks. */
        public static Settings forRock() {
            return new Settings(32, 3.0, 32, 40, 5, 4.0, 600);
        }
    }

    private final WorkSource source;
    private final WorkerBody body;
    private final Position home;
    private final Consumer<Map<ResourceId, Integer>> delivery;
    private final Settings settings;
    private static final int AVOID_RADIUS = 3;

    private final Map<Phase, Supplier<Phase>> handlers = new EnumMap<>(Phase.class);
    /** Unreachable worksite locations, with the step at which they may be tried again. */
    private final Map<Position, Long> avoided = new LinkedHashMap<>();
    private final TreeMap<ResourceId, Integer> carried = new TreeMap<>();

    private Phase phase = Phase.SEARCHING;
    private Worksite site;
    private long steps;
    private int stepsInPhase;
    private int searchCooldown;

    public GatheringTask(WorkSource source, WorkerBody body, Position home,
                         Consumer<Map<ResourceId, Integer>> delivery, Settings settings) {
        this.source = Objects.requireNonNull(source, "source");
        this.body = Objects.requireNonNull(body, "body");
        this.home = Objects.requireNonNull(home, "home");
        this.delivery = Objects.requireNonNull(delivery, "delivery");
        this.settings = Objects.requireNonNull(settings, "settings");
        handlers.put(Phase.SEARCHING, this::search);
        handlers.put(Phase.WALKING, this::walkToSite);
        handlers.put(Phase.WORKING, this::work);
        handlers.put(Phase.RETURNING, this::returnHome);
    }

    @Override
    public void step() {
        steps++;
        var next = handlers.get(phase).get();
        stepsInPhase = next == phase ? stepsInPhase + 1 : 0;
        phase = next;
    }

    /** The worker leaves the job (reassigned, unloaded): whatever it carries is handed in. */
    @Override
    public void stop() {
        deliverCarried();
        site = null;
        phase = Phase.SEARCHING;
    }

    public Phase phase() {
        return phase;
    }

    public Map<ResourceId, Integer> carried() {
        return Collections.unmodifiableMap(carried);
    }

    private Phase search() {
        if (searchCooldown > 0) {
            searchCooldown--;
            return Phase.SEARCHING;
        }
        avoided.values().removeIf(until -> until <= steps);
        var found = source.worksitesNear(home, settings.searchRadius())
                .filter(candidate -> !isAvoided(candidate.location()))
                .findFirst();
        if (found.isPresent()) {
            site = found.get();
            return Phase.WALKING;
        }
        return carried.isEmpty() ? rest() : Phase.RETURNING;
    }

    private Phase walkToSite() {
        if (body.isNear(site.location(), settings.reach())) {
            return Phase.WORKING;
        }
        if (stepsInPhase >= settings.walkTimeoutSteps()) {
            avoided.put(site.location(), steps + settings.avoidUnreachableSteps());
            return Phase.SEARCHING;
        }
        body.walkTo(site.location());
        return Phase.WALKING;
    }

    private Phase work() {
        if (site.finished()) {
            site.complete();
            return isFull() ? Phase.RETURNING : Phase.SEARCHING;
        }
        if (isFull()) {
            return Phase.RETURNING;
        }
        site.workOnce().forEach((item, count) -> carried.merge(item, count, Integer::sum));
        return Phase.WORKING;
    }

    private Phase returnHome() {
        if (body.isNear(home, settings.homeRadius()) || stepsInPhase >= settings.walkTimeoutSteps()) {
            deliverCarried();
            return Phase.SEARCHING;
        }
        body.walkTo(home);
        return Phase.RETURNING;
    }

    /** Unreachable places come in patches (across water, up a cliff): avoid the whole patch. */
    private boolean isAvoided(Position location) {
        long radius = (long) AVOID_RADIUS * AVOID_RADIUS;
        return avoided.keySet().stream().anyMatch(place -> place.distanceSquared(location) <= radius);
    }

    private Phase rest() {
        searchCooldown = settings.searchCooldownSteps() - 1;
        return Phase.SEARCHING;
    }

    private void deliverCarried() {
        if (!carried.isEmpty()) {
            delivery.accept(Map.copyOf(carried));
            carried.clear();
        }
    }

    private boolean isFull() {
        return carried.values().stream().mapToInt(Integer::intValue).sum() >= settings.carryCapacity();
    }
}
