package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.Objects;

/**
 * A place in the world a mission sends the player to (decision missoes §11): a hideout's site, a
 * neighbour village's center, the spot a traveller told of. {@code name} is its plain name where it
 * has one the server knows (a village's), empty where the words name it ({@code the hideout}).
 */
public record Place(Position at, String name) {

    public Place {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(name, "name");
    }

    /** A place with no name of its own. */
    public static Place at(Position at) {
        return new Place(at, "");
    }

    /** Whether {@code where} is within {@code radius} blocks of it, across the ground (height not counted). */
    public boolean near(Position where, int radius) {
        return at.horizontalDistanceSquared(where) <= (long) radius * radius;
    }

    /** How far {@code from} is from it, across the ground, in whole blocks. */
    public int distance(Position from) {
        return (int) Math.round(Math.sqrt(at.horizontalDistanceSquared(from)));
    }
}
