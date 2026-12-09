package com.devscafe.citymustgrow.core.edit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class BoxTest {

    private static final Box BOX = Box.between(new Position(4, 70, -2), new Position(1, 64, 3));

    @Test
    void two_corners_span_a_box_whichever_way_round_they_were_picked() {
        assertThat(BOX.min()).isEqualTo(new Position(1, 64, -2));
        assertThat(BOX.max()).isEqualTo(new Position(4, 70, 3));
        assertThat(BOX.width()).isEqualTo(4);
        assertThat(BOX.height()).isEqualTo(7);
        assertThat(BOX.depth()).isEqualTo(6);
        assertThat(BOX.volume()).isEqualTo(168);
        assertThat(Box.between(Position.ORIGIN, Position.ORIGIN).volume()).isEqualTo(1);
        assertThatThrownBy(() -> new Box(new Position(1, 0, 0), Position.ORIGIN)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void a_block_is_inside_on_a_face_or_on_a_wall() {
        assertThat(BOX.contains(new Position(2, 66, 0))).isTrue();
        assertThat(BOX.contains(new Position(5, 66, 0))).isFalse();
        assertThat(BOX.onFace(new Position(2, 66, 0))).isFalse();
        // The floor is a face and no wall; a side is both.
        assertThat(BOX.onFace(new Position(2, 64, 0))).isTrue();
        assertThat(BOX.onWall(new Position(2, 64, 0))).isFalse();
        assertThat(BOX.onWall(new Position(1, 66, 0))).isTrue();
        assertThat(BOX.onFace(new Position(1, 66, 0))).isTrue();
        assertThat(BOX.onWall(new Position(0, 66, 0))).isFalse();
    }

    @Test
    void it_grows_towards_where_it_is_pushed() {
        assertThat(BOX.grown(0, 3, 0)).isEqualTo(new Box(BOX.min(), new Position(4, 73, 3)));
        assertThat(BOX.grown(-2, 0, 0)).isEqualTo(new Box(new Position(-1, 64, -2), BOX.max()));
        assertThat(BOX.grown(0, 0, 0)).isEqualTo(BOX);
    }

    @Test
    void it_shrinks_from_the_side_named_and_never_to_nothing() {
        assertThat(BOX.shrunk(0, 3, 0)).isEqualTo(new Box(BOX.min(), new Position(4, 67, 3)));
        assertThat(BOX.shrunk(0, 0, -2)).isEqualTo(new Box(new Position(1, 64, 0), BOX.max()));
        // Ten off a box four wide: the west column is what is left.
        assertThat(BOX.shrunk(10, 0, 0)).isEqualTo(new Box(BOX.min(), new Position(1, 70, 3)));
        assertThat(BOX.shrunk(-10, 0, 0)).isEqualTo(new Box(new Position(4, 64, -2), BOX.max()));
    }

    @Test
    void it_moves_whole_and_is_walked_from_the_ground_up() {
        assertThat(BOX.moved(2, -1, 5)).isEqualTo(new Box(new Position(3, 63, 3), new Position(6, 69, 8)));
        var walked = new ArrayList<Position>();
        Box.between(Position.ORIGIN, new Position(1, 1, 1)).forEach(walked::add);
        assertThat(walked).containsExactly(new Position(0, 0, 0), new Position(1, 0, 0), new Position(0, 0, 1),
                new Position(1, 0, 1), new Position(0, 1, 0), new Position(1, 1, 0), new Position(0, 1, 1),
                new Position(1, 1, 1));
    }
}
