package com.devscafe.citymustgrow.core.network;

/** Port: the ground a road would cross, column by column. */
@FunctionalInterface
public interface RoadGround {

    /** What a road makes of the top of a column. Costs are relative to open land. */
    enum Ground {
        /** Natural soil, sand, stone or an existing path: cheap to cross and to pave. */
        OPEN(1, true),
        /** Buildings, trees, crops: crossed only when there is no way round. */
        ROUGH(8, true),
        /** Water: crossed only by a short bridge (see {@link RoadPlanner.Settings#maxBridge()}). */
        WATER(6, false),
        /** Lava: never crossed. */
        LAVA(0, false),
        /** Not loaded: assumed open, height unknown; paved later, when someone is there. */
        UNKNOWN(1, true);

        private final int cost;
        private final boolean passable;

        Ground(int cost, boolean passable) {
            this.cost = cost;
            this.passable = passable;
        }

        public int cost() {
            return cost;
        }

        public boolean passable() {
            return passable;
        }

        public boolean known() {
            return this != UNKNOWN;
        }
    }

    /** {@code y} is the height of the top block; meaningless for {@link Ground#UNKNOWN}. */
    record Cell(int y, Ground ground) {
    }

    Cell cell(int x, int z);
}
