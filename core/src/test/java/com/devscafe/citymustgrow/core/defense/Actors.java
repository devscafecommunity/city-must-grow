package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.UUID;

/** Test helpers: actors with readable, ordered ids on a flat world at y = 64. */
final class Actors {

    static final DefenseSettings SETTINGS = DefenseSettings.defaults();

    private Actors() {
    }

    static UUID id(int n) {
        return new UUID(0, n);
    }

    static Actor at(int n, int x, int z) {
        return new Actor(id(n), pos(x, z));
    }

    static Position pos(int x, int z) {
        return new Position(x, 64, z);
    }
}
