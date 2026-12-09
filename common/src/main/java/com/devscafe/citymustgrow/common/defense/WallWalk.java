package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;

/**
 * The walk on top of a village's wall as the defense sees it: the posts archers stand on
 * ({@link com.devscafe.citymustgrow.core.defense.WallPosts}), each with its way up, and every spot
 * of the stairs and of the walk somebody can get to from them.
 *
 * @param posts where to stand (the feet), and the stairs that lead there
 * @param way   where one stands on each step of the stairs and on each column of the walk they lead to
 */
public record WallWalk(Map<Position, WayUp> posts, Set<Position> way) {

    /** No wall to stand on. */
    public static final WallWalk NONE = new WallWalk(Map.of(), Set.of());

    /**
     * The stairs up to a post: {@code foot}, the ground before the first step, and {@code head},
     * the top of the wall where the last step ends.
     */
    public record WayUp(Position foot, Position head) {
    }

    public WallWalk {
        posts = Map.copyOf(posts);
        way = Set.copyOf(way);
    }

    /** Whether someone standing {@code at} is on the stairs or on the walk already. */
    public boolean onWay(BlockPos at) {
        for (int dy = -1; dy <= 1; dy++) {
            if (way.contains(new Position(at.getX(), at.getY() + dy, at.getZ()))) {
                return true;
            }
        }
        return false;
    }
}
