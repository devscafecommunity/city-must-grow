package com.devscafe.citymustgrow.core.edit;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.Objects;
import java.util.function.Consumer;

/** A box of blocks between two corners, both inside it. */
public record Box(Position min, Position max) {

    public Box {
        Objects.requireNonNull(min, "min");
        Objects.requireNonNull(max, "max");
        if (min.x() > max.x() || min.y() > max.y() || min.z() > max.z()) {
            throw new IllegalArgumentException("min " + min + " is past max " + max);
        }
    }

    /** The box two blocks span, whichever way round they were picked. */
    public static Box between(Position first, Position second) {
        return new Box(
                new Position(Math.min(first.x(), second.x()), Math.min(first.y(), second.y()), Math.min(first.z(), second.z())),
                new Position(Math.max(first.x(), second.x()), Math.max(first.y(), second.y()), Math.max(first.z(), second.z())));
    }

    public int width() {
        return max.x() - min.x() + 1;
    }

    public int height() {
        return max.y() - min.y() + 1;
    }

    public int depth() {
        return max.z() - min.z() + 1;
    }

    public long volume() {
        return (long) width() * height() * depth();
    }

    public boolean contains(Position at) {
        return at.x() >= min.x() && at.x() <= max.x() && at.y() >= min.y() && at.y() <= max.y()
                && at.z() >= min.z() && at.z() <= max.z();
    }

    /** On any of the box's six faces. */
    public boolean onFace(Position at) {
        return contains(at) && (onWall(at) || at.y() == min.y() || at.y() == max.y());
    }

    /** On one of the box's four sides (not only its floor or its ceiling). */
    public boolean onWall(Position at) {
        return contains(at) && (at.x() == min.x() || at.x() == max.x() || at.z() == min.z() || at.z() == max.z());
    }

    /**
     * The box grown towards (dx, dy, dz): a positive amount pushes its far side out, a negative
     * one its near side. {@code grown(0, 3, 0)} is three blocks taller, {@code grown(-2, 0, 0)}
     * two blocks wider to the west.
     */
    public Box grown(int dx, int dy, int dz) {
        return new Box(
                new Position(min.x() + Math.min(dx, 0), min.y() + Math.min(dy, 0), min.z() + Math.min(dz, 0)),
                new Position(max.x() + Math.max(dx, 0), max.y() + Math.max(dy, 0), max.z() + Math.max(dz, 0)));
    }

    /**
     * The box with its side towards (dx, dy, dz) pulled in by that much, never to less than one
     * block: {@code shrunk(0, 3, 0)} loses three blocks off its top.
     */
    public Box shrunk(int dx, int dy, int dz) {
        int minX = min.x() - Math.min(dx, 0);
        int minY = min.y() - Math.min(dy, 0);
        int minZ = min.z() - Math.min(dz, 0);
        int maxX = max.x() - Math.max(dx, 0);
        int maxY = max.y() - Math.max(dy, 0);
        int maxZ = max.z() - Math.max(dz, 0);
        // Pulled past the other side: one block is left, on the side that did not move.
        if (minX > maxX) {
            minX = maxX = dx > 0 ? min.x() : max.x();
        }
        if (minY > maxY) {
            minY = maxY = dy > 0 ? min.y() : max.y();
        }
        if (minZ > maxZ) {
            minZ = maxZ = dz > 0 ? min.z() : max.z();
        }
        return new Box(new Position(minX, minY, minZ), new Position(maxX, maxY, maxZ));
    }

    public Box moved(int dx, int dy, int dz) {
        return new Box(new Position(min.x() + dx, min.y() + dy, min.z() + dz),
                new Position(max.x() + dx, max.y() + dy, max.z() + dz));
    }

    /** Every block of the box, bottom layer first, each layer row by row. */
    public void forEach(Consumer<Position> visit) {
        for (int y = min.y(); y <= max.y(); y++) {
            for (int z = min.z(); z <= max.z(); z++) {
                for (int x = min.x(); x <= max.x(); x++) {
                    visit.accept(new Position(x, y, z));
                }
            }
        }
    }
}
