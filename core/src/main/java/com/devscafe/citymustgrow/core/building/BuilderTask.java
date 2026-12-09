package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.core.building.ConstructionWorld.Result;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.work.WorkerBody;
import com.devscafe.citymustgrow.core.work.WorkerTask;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A builder at work: walks to the lot, then places one block per step following
 * {@link BuildOrder}. Steps that change nothing (clearing air, blocks built by others) do not cost
 * a turn; a hard block costs more than one ({@link ConstructionWorld#effort}, R2.7). Progress lives in the {@link Construction}, so another builder (or the same one after a
 * restart) carries on where this one stopped; an unloaded lot simply waits.
 */
public final class BuilderTask implements WorkerTask {

    public enum Phase { WALKING, BUILDING, DONE }

    /** No-op steps skipped per turn at most, so one turn never scans a whole building. */
    private static final int MAX_FREE_STEPS = 256;

    private final Construction construction;
    private final Blueprint blueprint;
    private final ConstructionWorld world;
    private final WorkerBody body;
    private final Runnable progressed;
    private final Runnable done;
    private final List<Placement> steps;
    private final Position lotCenter;
    private final double reach;
    private final Map<Phase, Supplier<Phase>> handlers = new EnumMap<>(Phase.class);
    private Phase phase = Phase.WALKING;
    /** Turns still spent on the last block placed. */
    private int resting;

    public BuilderTask(Construction construction, Blueprint blueprint, ConstructionWorld world, WorkerBody body,
                       Runnable progressed, Runnable done) {
        this(construction, blueprint, BuildOrder.steps(blueprint), world, body, progressed, done);
    }

    /** As above, following {@code steps} (an improvement's: {@link BuildOrder#upgrade}). */
    public BuilderTask(Construction construction, Blueprint blueprint, List<Placement> steps, ConstructionWorld world,
                       WorkerBody body, Runnable progressed, Runnable done) {
        this.construction = Objects.requireNonNull(construction, "construction");
        this.blueprint = Objects.requireNonNull(blueprint, "blueprint");
        this.world = Objects.requireNonNull(world, "world");
        this.body = Objects.requireNonNull(body, "body");
        this.progressed = Objects.requireNonNull(progressed, "progressed");
        this.done = Objects.requireNonNull(done, "done");
        this.steps = List.copyOf(steps);
        var lot = construction.lot();
        this.lotCenter = new Position(lot.origin().x() + lot.width() / 2, lot.origin().y() + 1, lot.origin().z() + lot.depth() / 2);
        this.reach = Math.max(lot.width(), lot.depth());
        handlers.put(Phase.WALKING, this::walk);
        handlers.put(Phase.BUILDING, this::build);
        handlers.put(Phase.DONE, () -> Phase.DONE);
    }

    @Override
    public void step() {
        phase = handlers.get(phase).get();
    }

    /** Leaving the job: progress is already in the construction, nothing else to hand in. */
    @Override
    public void stop() {
    }

    @Override
    public boolean finished() {
        return phase == Phase.DONE;
    }

    public Phase phase() {
        return phase;
    }

    private Phase walk() {
        if (body.isNear(lotCenter, reach)) {
            return Phase.BUILDING;
        }
        body.walkTo(lotCenter);
        return Phase.WALKING;
    }

    private Phase build() {
        if (resting > 0) {
            resting--;
            return Phase.BUILDING;
        }
        for (int free = 0; free <= MAX_FREE_STEPS; free++) {
            if (construction.stepsDone() >= steps.size()) {
                done.run();
                return Phase.DONE;
            }
            var step = steps.get(construction.stepsDone());
            var at = Orientation.place(construction.lot(), blueprint, construction.rotation(), step);
            var result = world.place(at, blueprint, step, construction.rotation());
            if (result == Result.UNLOADED) {
                return Phase.BUILDING;
            }
            construction.advance();
            progressed.run();
            if (result == Result.PLACED) {
                resting = Math.max(1, world.effort(blueprint, step)) - 1;
                return Phase.BUILDING;
            }
        }
        return Phase.BUILDING;
    }
}
