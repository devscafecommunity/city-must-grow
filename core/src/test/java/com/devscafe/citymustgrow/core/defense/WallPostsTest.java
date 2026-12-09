package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.defense.WallPlan.Stair;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import org.junit.jupiter.api.Test;

/** Posts on the walk of the wall: only where the stairs lead, at the ends first, apart from each other. */
class WallPostsTest {

    private static final int TOP = 68;

    private static Position at(int x, int z) {
        return new Position(x, 0, z);
    }

    /** A straight wall along x from 0 to {@code length - 1}, each column as high as {@code top} says. */
    private static Map<Position, Integer> wall(int length, IntUnaryOperator top) {
        var walk = new LinkedHashMap<Position, Integer>();
        for (int x = 0; x < length; x++) {
            walk.put(at(x, 0), top.applyAsInt(x));
        }
        return walk;
    }

    private static Stair stairAt(int x) {
        return new Stair(at(x, 0), 0, 1, Walls.RAMPART);
    }

    @Test
    void a_walk_has_a_post_at_each_end_and_others_apart_along_it_and_the_head_of_the_stairs_is_free() {
        var posts = WallPosts.of(wall(40, x -> TOP), List.of(stairAt(2)));

        var where = posts.posts().stream().map(WallPosts.Post::at).toList();
        assertThat(where).startsWith(new Position(0, TOP, 0), new Position(39, TOP, 0));
        assertThat(where).doesNotContain(new Position(2, TOP, 0));
        assertThat(where).hasSizeBetween(4, 5);
        for (var one : where) {
            for (var other : where) {
                assertThat(one.equals(other) || Math.abs(one.x() - other.x()) >= WallPosts.SPACING).isTrue();
            }
        }
        assertThat(posts.posts()).allMatch(post -> post.stair().equals(stairAt(2)));
        assertThat(posts.reached()).hasSize(40);
    }

    @Test
    void a_walk_with_no_stairs_built_has_no_post() {
        assertThat(WallPosts.of(wall(40, x -> TOP), List.of()).posts()).isEmpty();
        // Stairs planned by a column that does not stand yet lead nowhere.
        var gap = wall(40, x -> TOP);
        gap.remove(at(2, 0));
        assertThat(WallPosts.of(gap, List.of(stairAt(2))).posts()).isEmpty();
    }

    @Test
    void the_walk_ends_at_a_gap_and_at_a_step_of_two_blocks() {
        // Columns 20 and 21 are not built: beyond them nobody gets.
        var gap = wall(40, x -> TOP);
        gap.remove(at(20, 0));
        gap.remove(at(21, 0));
        var before = WallPosts.of(gap, List.of(stairAt(2)));
        assertThat(before.reached().keySet()).allMatch(column -> column.x() < 20);
        assertThat(before.posts()).extracting(post -> post.at().x()).contains(0, 19).allMatch(x -> x < 20);

        // A cliff: from column 20 on the wall is two blocks higher. A slope of a block a column is walked.
        var cliff = WallPosts.of(wall(40, x -> x < 20 ? TOP : TOP + 2), List.of(stairAt(2)));
        assertThat(cliff.reached().keySet()).allMatch(column -> column.x() < 20);
        var slope = WallPosts.of(wall(40, x -> TOP + x / 4), List.of(stairAt(2)));
        assertThat(slope.reached()).hasSize(40);
        assertThat(slope.posts()).extracting(WallPosts.Post::at).contains(new Position(39, TOP + 9, 0));
    }

    @Test
    void each_post_is_reached_by_the_stairs_nearest_it_along_the_walk() {
        var posts = WallPosts.of(wall(60, x -> TOP), List.of(stairAt(2), stairAt(57)));

        assertThat(posts.posts()).isNotEmpty().allSatisfy(post ->
                assertThat(post.stair()).isEqualTo(post.at().x() < 30 ? stairAt(2) : stairAt(57)));
    }

    @Test
    void a_wall_of_one_column_by_its_stairs_still_has_its_post() {
        var posts = WallPosts.of(wall(1, x -> TOP), List.of(stairAt(0)));

        assertThat(posts.posts()).extracting(WallPosts.Post::at).containsExactly(new Position(0, TOP, 0));
    }
}
