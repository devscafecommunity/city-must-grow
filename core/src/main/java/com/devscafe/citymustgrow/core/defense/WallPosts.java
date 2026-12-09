package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where archers stand on a wall of whole blocks: posts along its walk, the top of the columns
 * that stand.
 *
 * <p>Only what somebody can walk to counts: the walk is followed from the head of every flight of
 * stairs that is built, column to column side by side, as long as the top does not rise or drop
 * more than a block. A stretch whose stairs are not built yet, or beyond a gap or a cliff, has no
 * post. On what is reached, a post goes at each end (by a gateway, where the wall meets water or
 * just stops: where whoever comes in comes in), then one every {@link #SPACING} columns or so. The
 * head of a flight is kept free, so nobody stands in the way up.
 */
public final class WallPosts {

    /** Two posts are at least this many columns apart. */
    public static final int SPACING = 8;

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** A post: where to stand ({@code at}, the feet) and the stairs that lead up to it. */
    public record Post(Position at, WallPlan.Stair stair) {
    }

    private final List<Post> posts;
    private final Map<Position, Integer> reached;

    private WallPosts(List<Post> posts, Map<Position, Integer> reached) {
        this.posts = List.copyOf(posts);
        this.reached = reached;
    }

    /**
     * @param walk   the columns that stand (y 0) and, for each, the y of the first free block on
     *               top of it: where one stands
     * @param stairs the flights of stairs that are built, all their steps
     */
    public static WallPosts of(Map<Position, Integer> walk, Collection<WallPlan.Stair> stairs) {
        var from = new LinkedHashMap<Position, WallPlan.Stair>();
        var queue = new ArrayDeque<Position>();
        stairs.stream().sorted(Comparator.comparing(WallPlan.Stair::wall))
                .filter(stair -> walk.containsKey(stair.wall()))
                .forEach(stair -> {
                    if (from.putIfAbsent(stair.wall(), stair) == null) {
                        queue.add(stair.wall());
                    }
                });
        var heads = List.copyOf(from.keySet());
        while (!queue.isEmpty()) {
            var at = queue.poll();
            for (var next : beside(at, walk)) {
                if (from.putIfAbsent(next, from.get(at)) == null) {
                    queue.add(next);
                }
            }
        }
        var reached = new LinkedHashMap<Position, Integer>();
        from.keySet().forEach(column -> reached.put(column, walk.get(column)));

        // Ends first, then along the walk from the stairs.
        var candidates = new ArrayList<Position>();
        from.keySet().stream().filter(column -> beside(column, walk).size() < 2).sorted().forEach(candidates::add);
        from.keySet().stream().filter(column -> !candidates.contains(column)).forEach(candidates::add);
        var chosen = new ArrayList<Position>();
        for (var column : candidates) {
            boolean head = heads.contains(column) && from.size() > 1;
            if (!head && chosen.stream().noneMatch(other -> apart(column, other) < SPACING)) {
                chosen.add(column);
            }
        }
        return new WallPosts(chosen.stream()
                .map(column -> new Post(new Position(column.x(), walk.get(column), column.z()), from.get(column)))
                .toList(), reached);
    }

    /** The posts, the ends of the walk first. */
    public List<Post> posts() {
        return posts;
    }

    /** Every column of the walk somebody can get to from the stairs (y 0), and where one stands on it. */
    public Map<Position, Integer> reached() {
        return java.util.Collections.unmodifiableMap(reached);
    }

    /** The columns beside {@code at} one can step to: standing, and a block higher or lower at most. */
    private static List<Position> beside(Position at, Map<Position, Integer> walk) {
        var beside = new ArrayList<Position>();
        int top = walk.get(at);
        for (var side : SIDES) {
            var next = new Position(at.x() + side[0], 0, at.z() + side[1]);
            var other = walk.get(next);
            if (other != null && Math.abs(other - top) <= 1) {
                beside.add(next);
            }
        }
        return beside;
    }

    private static int apart(Position a, Position b) {
        return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z()));
    }
}
