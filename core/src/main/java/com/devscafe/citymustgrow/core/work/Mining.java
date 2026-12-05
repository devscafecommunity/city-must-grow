package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The village's mine: a staircase, never a shaft. From an entrance outside the village it goes
 * down one block for every block forward ({@link #DEPTH} steps, three blocks of headroom so anyone
 * walks up and down it), then runs level as a two-high gallery ({@link #GALLERY} blocks). The
 * stairs are the way out at any time: nothing is dug straight down or straight up. Every
 * {@link #LIGHT_EVERY} columns the miner puts a torch on the floor, so it never works in the dark.
 * The mine ends where digging on would open it onto water, lava or a cave, or meets something that
 * would fall or was built; the village then starts a new one elsewhere.
 *
 * <p>One block is dug per worksite, column by column from the top, so the miner always stands on
 * the step it just made.
 */
public final class Mining implements WorkSource {

    /** Which way the mine runs, one block at a time along x or z. */
    public record Heading(int dx, int dz) {
        public static final Heading EAST = new Heading(1, 0);
        public static final Heading WEST = new Heading(-1, 0);
        public static final Heading SOUTH = new Heading(0, 1);
        public static final Heading NORTH = new Heading(0, -1);
    }

    public static final int DEPTH = 16;
    public static final int GALLERY = 24;
    public static final int LIGHT_EVERY = 4;
    /** The mine starts at least this far from the village center, outside its houses. */
    public static final int MIN_DISTANCE = 16;

    private final Underground ground;
    private final Position center;
    private final int radius;
    private List<Position> plan = List.of();
    private Position entrance = Position.ORIGIN;
    private Set<Position> dug = new LinkedHashSet<>();
    private int next;
    private int mines;

    public Mining(Underground ground, Position center, int radius) {
        this.ground = ground;
        this.center = center;
        this.radius = radius;
    }

    @Override
    public Stream<Worksite> worksitesNear(Position around, int searchRadius) {
        return nextBlock().stream().map(Dig::new);
    }

    /** Mines started so far (a new one each time the last ended). */
    public int mines() {
        return mines;
    }

    /** The blocks of a staircase mine from {@code entrance} (where its digger stands), in digging order. */
    public static List<Position> plan(Position entrance, Heading forward) {
        var blocks = new ArrayList<Position>();
        int x = entrance.x();
        int z = entrance.z();
        int feet = entrance.y();
        for (int step = 1; step <= DEPTH + GALLERY; step++) {
            x += forward.dx();
            z += forward.dz();
            boolean stairs = step <= DEPTH;
            if (stairs) {
                feet--;
            }
            // Top first: three high on the stairs (room to step down), two in the gallery.
            for (int up = stairs ? 2 : 1; up >= 0; up--) {
                blocks.add(new Position(x, feet + up, z));
            }
        }
        return List.copyOf(blocks);
    }

    /** Whether the plan's block at {@code index} is its column's floor (feet level): the column's last. */
    static boolean isFloor(List<Position> plan, int index) {
        return index + 1 >= plan.size() || plan.get(index + 1).x() != plan.get(index).x()
                || plan.get(index + 1).z() != plan.get(index).z();
    }

    /** The facing from the village center out through the entrance: mines head away from the houses. */
    static Heading outward(Position center, Position entrance) {
        int dx = entrance.x() - center.x();
        int dz = entrance.z() - center.z();
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx >= 0 ? Heading.EAST : Heading.WEST;
        }
        return dz >= 0 ? Heading.SOUTH : Heading.NORTH;
    }

    /** The next block to dig; at most one new mine is started per call (an ended one may be found again). */
    private Optional<Position> nextBlock() {
        boolean started = false;
        while (true) {
            if (next >= plan.size()) {
                if (started || !startMine()) {
                    return Optional.empty();
                }
                started = true;
            }
            var block = plan.get(next);
            switch (ground.kind(block)) {
                case OPEN -> {
                    dug.add(block);
                    next++;
                }
                case BLOCKED -> next = plan.size();
                case MINABLE -> {
                    if (ground.dangerBeside(block, planSoFar())) {
                        next = plan.size();
                    } else {
                        return Optional.of(block);
                    }
                }
            }
        }
    }

    private Set<Position> planSoFar() {
        var mine = new LinkedHashSet<>(dug);
        mine.addAll(plan.subList(0, Math.min(plan.size(), next + 3)));
        return mine;
    }

    private boolean startMine() {
        var entrance = ground.entrance(center, MIN_DISTANCE + mines * 4, radius);
        if (entrance.isEmpty()) {
            plan = List.of();
            return false;
        }
        this.entrance = entrance.get();
        plan = plan(this.entrance, outward(center, this.entrance));
        dug = new LinkedHashSet<>();
        next = 0;
        mines++;
        return true;
    }

    private final class Dig implements Worksite {

        private final Position block;
        private boolean done;

        Dig(Position block) {
            this.block = block;
        }

        @Override
        public Position location() {
            return block;
        }

        @Override
        public Map<ResourceId, Integer> workOnce() {
            done = true;
            if (next >= plan.size() || !plan.get(next).equals(block)) {
                return Map.of();
            }
            var yield = ground.dig(block);
            if (ground.kind(block) == Underground.Kind.MINABLE) {
                return yield; // not dug (mob griefing off): the mine waits here
            }
            dug.add(block);
            int column = Math.abs(block.x() - entrance.x()) + Math.abs(block.z() - entrance.z());
            if (isFloor(plan, next) && column % LIGHT_EVERY == 0) {
                ground.light(block);
            }
            next++;
            return yield;
        }

        @Override
        public boolean finished() {
            return done;
        }
    }
}
