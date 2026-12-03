package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * What one woodcutter does, one step at a time: find a natural tree, walk to it, fell it log by
 * log (top first), replant, carry the logs home and deliver them.
 *
 * <p>Pure state machine over the {@link Forest} and {@link WorkerBody} ports; the adapter calls
 * {@link #step()} at a fixed rate. Walking has a timeout, so a blocked villager never hangs:
 * unreachable trees are abandoned, and a load that cannot be carried home is delivered anyway.
 */
public final class WoodcutterTask {

    public enum Phase { SEARCHING, WALKING_TO_TREE, CHOPPING, RETURNING }

    /** Tunables, in blocks and steps. */
    public record Settings(int searchRadius, double reach, int carryCapacity, int walkTimeoutSteps,
                           int searchCooldownSteps, double homeRadius) {

        public static Settings defaults() {
            return new Settings(32, 3.5, 16, 40, 5, 4.0);
        }
    }

    private final Forest forest;
    private final WorkerBody body;
    private final Position home;
    private final Consumer<Map<ResourceId, Integer>> delivery;
    private final Settings settings;
    private final Map<Phase, Supplier<Phase>> handlers = new EnumMap<>(Phase.class);

    private Phase phase = Phase.SEARCHING;
    private Tree tree;
    private final Deque<Position> logsLeft = new ArrayDeque<>();
    private final TreeMap<ResourceId, Integer> carried = new TreeMap<>();
    private int stepsInPhase;
    private int searchCooldown;

    public WoodcutterTask(Forest forest, WorkerBody body, Position home,
                          Consumer<Map<ResourceId, Integer>> delivery, Settings settings) {
        this.forest = Objects.requireNonNull(forest, "forest");
        this.body = Objects.requireNonNull(body, "body");
        this.home = Objects.requireNonNull(home, "home");
        this.delivery = Objects.requireNonNull(delivery, "delivery");
        this.settings = Objects.requireNonNull(settings, "settings");
        handlers.put(Phase.SEARCHING, this::search);
        handlers.put(Phase.WALKING_TO_TREE, this::walkToTree);
        handlers.put(Phase.CHOPPING, this::chop);
        handlers.put(Phase.RETURNING, this::returnHome);
    }

    public void step() {
        var next = handlers.get(phase).get();
        stepsInPhase = next == phase ? stepsInPhase + 1 : 0;
        phase = next;
    }

    /** The worker leaves the job (reassigned, unloaded): whatever it carries is handed in. */
    public void stop() {
        deliverCarried();
        logsLeft.clear();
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
        var found = forest.findTree(home, settings.searchRadius());
        if (found.isEmpty()) {
            return restAfterSearch();
        }
        tree = found.get();
        logsLeft.clear();
        tree.logs().stream().sorted(Comparator.comparingInt(Position::y).reversed()).forEach(logsLeft::add);
        return Phase.WALKING_TO_TREE;
    }

    private Phase walkToTree() {
        if (body.isNear(tree.base(), settings.reach())) {
            return Phase.CHOPPING;
        }
        if (stepsInPhase >= settings.walkTimeoutSteps()) {
            return restAfterSearch();
        }
        body.walkTo(tree.base());
        return Phase.WALKING_TO_TREE;
    }

    private Phase chop() {
        if (carriedCount() >= settings.carryCapacity()) {
            return Phase.RETURNING;
        }
        if (logsLeft.isEmpty()) {
            forest.replant(tree);
            return Phase.RETURNING;
        }
        forest.fell(logsLeft.poll()).ifPresent(item -> carried.merge(item, 1, Integer::sum));
        return Phase.CHOPPING;
    }

    private Phase returnHome() {
        if (body.isNear(home, settings.homeRadius()) || stepsInPhase >= settings.walkTimeoutSteps()) {
            deliverCarried();
            return Phase.SEARCHING;
        }
        body.walkTo(home);
        return Phase.RETURNING;
    }

    private Phase restAfterSearch() {
        searchCooldown = settings.searchCooldownSteps() - 1;
        return Phase.SEARCHING;
    }

    private void deliverCarried() {
        if (!carried.isEmpty()) {
            delivery.accept(Map.copyOf(carried));
            carried.clear();
        }
    }

    private int carriedCount() {
        return carried.values().stream().mapToInt(Integer::intValue).sum();
    }
}
