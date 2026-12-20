package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.core.kernel.Chamfer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * The land a village may build on. It follows the village's shape instead of a circle round its
 * bell (third playtest: a village by a river filled its circle and stopped growing, with open land
 * just past it): the land is every column within {@link #HEART} of the center, plus every column
 * within {@link #REACH} of what the village is made of (its lots, the houses and streets the world
 * generated). So each building the village raises moves its land a little further out, and the
 * village grows the way it is already going. It never reaches past {@link #MAX_REACH} from the
 * center, nor into ground nearer to another village's center than to its own.
 */
public final class Land {

    /** Round the center, the land is the village's whatever is built there. */
    public static final int HEART = 48;
    /** A building may go this far from what the village already has. */
    public static final int REACH = 32;
    /** No land this far from the center, however the village has grown. */
    public static final int MAX_REACH = 128;

    private final Position center;
    /** The grid covers the center and this many columns on every side. */
    private final int span;
    private final int side;
    private final boolean[] inside;
    private final int radius;

    private Land(Position center, int span, boolean[] inside) {
        this.center = center;
        this.span = span;
        this.side = 2 * span + 1;
        this.inside = inside;
        long farthest = 0;
        for (int dz = -span; dz <= span; dz++) {
            for (int dx = -span; dx <= span; dx++) {
                if (inside[index(dx, dz)]) {
                    farthest = Math.max(farthest, (long) dx * dx + (long) dz * dz);
                }
            }
        }
        this.radius = (int) Math.ceil(Math.sqrt(farthest));
    }

    /** The land of a village with nothing built yet: the heart alone. */
    public static Land around(Position center) {
        return around(center, HEART);
    }

    /** A round land of this radius, whatever stands on it. */
    public static Land around(Position center, int radius) {
        int span = Math.max(0, radius);
        return new Land(center, span, disc(span, radius));
    }

    /**
     * The land of the village at {@code center} made of {@code built} (points along the edges of its
     * lots and generated pieces), with other villages at {@code neighbours}.
     */
    public static Land of(Position center, Collection<Position> built, Collection<Position> neighbours) {
        int span = MAX_REACH;
        int side = 2 * span + 1;
        var sources = new boolean[side * side];
        for (var point : built) {
            int dx = point.x() - center.x();
            int dz = point.z() - center.z();
            if (Math.abs(dx) <= span && Math.abs(dz) <= span) {
                sources[(dx + span) + (dz + span) * side] = true;
            }
        }
        var distance = Chamfer.distances(sources, side, side);
        var inside = disc(span, HEART);
        var rivals = neighbours.stream()
                .filter(other -> !other.equals(center))
                .filter(other -> other.horizontalDistanceSquared(center) <= 4L * MAX_REACH * MAX_REACH)
                .toList();
        for (int dz = -span; dz <= span; dz++) {
            for (int dx = -span; dx <= span; dx++) {
                int i = (dx + span) + (dz + span) * side;
                long fromCenter = (long) dx * dx + (long) dz * dz;
                inside[i] = (inside[i] || distance[i] <= REACH * Chamfer.STRAIGHT)
                        && fromCenter <= (long) MAX_REACH * MAX_REACH
                        && ours(center.x() + dx, center.z() + dz, fromCenter, rivals);
            }
        }
        return new Land(center, span, inside);
    }

    private static boolean ours(int x, int z, long fromCenter, List<Position> rivals) {
        for (var rival : rivals) {
            long dx = (long) x - rival.x();
            long dz = (long) z - rival.z();
            if (dx * dx + dz * dz < fromCenter) {
                return false;
            }
        }
        return true;
    }

    private static boolean[] disc(int span, int radius) {
        int side = 2 * span + 1;
        var disc = new boolean[side * side];
        for (int dz = -span; dz <= span; dz++) {
            for (int dx = -span; dx <= span; dx++) {
                disc[(dx + span) + (dz + span) * side] = (long) dx * dx + (long) dz * dz <= (long) radius * radius;
            }
        }
        return disc;
    }

    public Position center() {
        return center;
    }

    /** Whether the column is the village's to build on. */
    public boolean contains(int x, int z) {
        int dx = x - center.x();
        int dz = z - center.z();
        return Math.abs(dx) <= span && Math.abs(dz) <= span && inside[index(dx, dz)];
    }

    /** How far from the center the land reaches at its farthest, in blocks (rounded up). */
    public int radius() {
        return radius;
    }

    /**
     * The columns along the land's edge (inside, with a side on the outside), y that of the
     * center, in the order of the grid (z, then x).
     */
    public List<Position> edge() {
        var edge = new ArrayList<Position>();
        for (int dz = -span; dz <= span; dz++) {
            for (int dx = -span; dx <= span; dx++) {
                if (inside[index(dx, dz)] && !(within(dx - 1, dz) && within(dx + 1, dz)
                        && within(dx, dz - 1) && within(dx, dz + 1))) {
                    edge.add(new Position(center.x() + dx, center.y(), center.z() + dz));
                }
            }
        }
        return List.copyOf(edge);
    }

    /** A test of one column (x, z). */
    @FunctionalInterface
    public interface ColumnTest {
        boolean test(int x, int z);
    }

    /**
     * This land less the columns {@code keep} refuses (decision mao-do-cartografo: the land a
     * governor's orders leave to one building). The land's own shape is kept; only columns go.
     */
    public Land where(ColumnTest keep) {
        var kept = new boolean[inside.length];
        for (int dz = -span; dz <= span; dz++) {
            for (int dx = -span; dx <= span; dx++) {
                int i = index(dx, dz);
                kept[i] = inside[i] && keep.test(center.x() + dx, center.z() + dz);
            }
        }
        return new Land(center, span, kept);
    }

    private boolean within(int dx, int dz) {
        return Math.abs(dx) <= span && Math.abs(dz) <= span && inside[index(dx, dz)];
    }

    private int index(int dx, int dz) {
        return (dx + span) + (dz + span) * side;
    }
}
