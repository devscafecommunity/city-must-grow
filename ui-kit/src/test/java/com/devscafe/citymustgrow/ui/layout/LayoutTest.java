package com.devscafe.citymustgrow.ui.layout;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LayoutTest {

    /** A leaf of a fixed content size. */
    static final class Leaf extends Node {
        private final Size size;

        Leaf(int w, int h) {
            size = new Size(w, h);
        }

        @Override
        protected Size content(int maxWidth) {
            return size;
        }
    }

    /** A box laying its children out. */
    static final class Box extends Node {
    }

    /** A leaf whose text wraps: its height grows as its width shrinks. */
    static final class Wrapping extends Node {
        @Override
        protected Size content(int maxWidth) {
            int perLine = Math.max(1, maxWidth / 6);
            int lines = (60 + perLine - 1) / perLine;
            return new Size(Math.min(60, maxWidth), lines * 10);
        }
    }

    @Test
    void the_root_takes_the_whole_area_and_its_padding_keeps_its_children_in() {
        var child = new Leaf(10, 10).width(Sizing.fill()).height(Sizing.fill());
        Node root = new Box().padding(5).add(child);
        Layout.solve(root, new Rect(100, 50, 200, 100));
        assertThat(root.bounds()).isEqualTo(new Rect(100, 50, 200, 100));
        assertThat(child.bounds()).isEqualTo(new Rect(105, 55, 190, 90));
    }

    @Test
    void a_row_gives_fitted_children_their_size_and_shares_the_rest_by_weight() {
        var fit = new Leaf(30, 8);
        var fixed = new Leaf(5, 5).width(Sizing.fixed(20));
        var one = new Leaf(0, 0).width(Sizing.fill(1));
        var three = new Leaf(0, 0).width(Sizing.fill(3));
        Node row = new Box().axis(Axis.ROW).gap(2).add(fit, fixed, one, three);
        Layout.solve(row, new Rect(0, 0, 136, 20));
        // 136 - 30 - 20 - 3 gaps of 2 = 80, split 1:3.
        assertThat(fit.bounds()).isEqualTo(new Rect(0, 0, 30, 20));
        assertThat(fixed.bounds()).isEqualTo(new Rect(32, 0, 20, 20));
        assertThat(one.bounds()).isEqualTo(new Rect(54, 0, 20, 20));
        assertThat(three.bounds()).isEqualTo(new Rect(76, 0, 60, 20));
    }

    @Test
    void shares_add_up_to_all_that_was_left_whatever_the_rounding() {
        var a = new Leaf(0, 0).width(Sizing.fill());
        var b = new Leaf(0, 0).width(Sizing.fill());
        var c = new Leaf(0, 0).width(Sizing.fill());
        Node row = new Box().axis(Axis.ROW).add(a, b, c);
        Layout.solve(row, new Rect(0, 0, 100, 10));
        assertThat(a.bounds().width() + b.bounds().width() + c.bounds().width()).isEqualTo(100);
        assertThat(c.bounds().right()).isEqualTo(100);
    }

    @Test
    void a_column_stacks_its_children_with_their_gaps_and_stretches_them_across() {
        var top = new Leaf(40, 10);
        var bottom = new Leaf(20, 12);
        Node column = new Box().axis(Axis.COLUMN).gap(4).add(top, bottom);
        Layout.solve(column, new Rect(0, 0, 100, 100));
        assertThat(top.bounds()).isEqualTo(new Rect(0, 0, 100, 10));
        assertThat(bottom.bounds()).isEqualTo(new Rect(0, 14, 100, 12));
    }

    @Test
    void children_sit_where_their_parent_aligns_them_across_and_along() {
        var child = new Leaf(20, 10);
        Node row = new Box().axis(Axis.ROW).alignAcross(Align.CENTER).alignAlong(Align.END).add(child);
        Layout.solve(row, new Rect(0, 0, 100, 30));
        assertThat(child.bounds()).isEqualTo(new Rect(80, 10, 20, 10));

        var a = new Leaf(10, 10);
        var b = new Leaf(10, 10);
        var c = new Leaf(10, 10);
        Node spread = new Box().axis(Axis.ROW).alignAlong(Align.BETWEEN).alignAcross(Align.START).add(a, b, c);
        Layout.solve(spread, new Rect(0, 0, 100, 10));
        assertThat(a.bounds().x()).isZero();
        assertThat(b.bounds().x()).isEqualTo(45);
        assertThat(c.bounds().x()).isEqualTo(90);
    }

    @Test
    void a_box_fitted_to_its_content_measures_its_children_its_gaps_and_its_padding() {
        Node row = new Box().axis(Axis.ROW).gap(3).padding(Insets.of(2, 4)).add(new Leaf(10, 6), new Leaf(20, 9));
        assertThat(Layout.measure(row, 500)).isEqualTo(new Size(4 + 10 + 3 + 20 + 4, 2 + 9 + 2));
        Node column = new Box().axis(Axis.COLUMN).gap(3).add(new Leaf(10, 6), new Leaf(20, 9));
        assertThat(Layout.measure(column, 500)).isEqualTo(new Size(20, 18));
        Node fixed = new Box().size(50, 40).add(new Leaf(200, 200));
        assertThat(Layout.measure(fixed, 500)).isEqualTo(new Size(50, 40));
        Node least = new Box().minSize(30, 16).add(new Leaf(10, 6));
        assertThat(Layout.measure(least, 500)).isEqualTo(new Size(30, 16));
    }

    @Test
    void text_that_wraps_is_as_tall_as_the_width_its_column_gives_it() {
        var text = new Wrapping();
        var under = new Leaf(10, 5);
        Node column = new Box().axis(Axis.COLUMN).add(text, under);
        Layout.solve(column, new Rect(0, 0, 30, 200));
        // 30 wide: 5 characters a line, 12 lines.
        assertThat(text.bounds().height()).isEqualTo(120);
        assertThat(under.bounds().y()).isEqualTo(120);
        // 60 wide: 10 characters a line, 6 lines.
        Layout.solve(column, new Rect(0, 0, 60, 200));
        assertThat(text.bounds().height()).isEqualTo(60);
        assertThat(under.bounds().y()).isEqualTo(60);
    }

    @Test
    void what_does_not_fit_is_cut_to_its_parent_not_overflowed() {
        var wide = new Leaf(300, 10);
        var after = new Leaf(50, 10);
        Node row = new Box().axis(Axis.ROW).add(wide, after);
        Layout.solve(row, new Rect(0, 0, 100, 10));
        assertThat(wide.bounds().right()).isLessThanOrEqualTo(100);
        assertThat(after.bounds().width()).isZero();
        var tall = new Leaf(10, 500);
        Node column = new Box().axis(Axis.COLUMN).add(tall);
        Layout.solve(column, new Rect(0, 0, 10, 40));
        assertThat(tall.bounds().height()).isEqualTo(40);
    }

    @Test
    void a_stack_lays_every_child_on_the_whole_inside() {
        var under = new Leaf(10, 10).grow();
        var over = new Leaf(20, 8);
        Node stack = new Box().axis(Axis.STACK).alignAcross(Align.CENTER).padding(2).add(under, over);
        Layout.solve(stack, new Rect(0, 0, 44, 24));
        assertThat(under.bounds()).isEqualTo(new Rect(2, 2, 40, 20));
        assertThat(over.bounds()).isEqualTo(new Rect(12, 8, 20, 8));
    }

    @Test
    void the_path_under_the_pointer_goes_down_to_the_deepest_box_the_last_drawn_first() {
        var leaf = new Leaf(10, 10);
        var inner = new Box().axis(Axis.ROW).add(leaf);
        var cover = new Leaf(0, 0).grow();
        Node root = new Box().axis(Axis.STACK).add(inner, cover);
        Layout.solve(root, new Rect(0, 0, 50, 50));
        // The cover is drawn last, over the row: the pointer is on it.
        assertThat(Layout.path(root, 5, 5)).containsExactly(root, cover);
        assertThat(Layout.path(root, 60, 5)).isEmpty();
        Node plain = new Box().axis(Axis.ROW).add(new Box().axis(Axis.ROW).add(leaf));
        Layout.solve(plain, new Rect(0, 0, 50, 50));
        assertThat(Layout.path(plain, 5, 5)).hasSize(3).endsWith(leaf);
        // The inner row is as wide as its leaf: past it, only the outer one.
        assertThat(Layout.path(plain, 30, 5)).containsExactly(plain);
    }

    /**
     * Playtest 2026-12-17: the market's list did not scroll, because the message an empty list
     * shows lies over it in a stack, and only the box drawn last was asked. Every box under the
     * pointer is asked, the one on top first.
     */
    @Test
    void every_box_under_the_pointer_is_asked_the_deepest_of_the_last_drawn_first() {
        var leaf = new Leaf(10, 10);
        var inner = new Box().axis(Axis.ROW).add(leaf);
        var cover = new Leaf(0, 0).grow();
        Node root = new Box().axis(Axis.STACK).add(inner, cover);
        Layout.solve(root, new Rect(0, 0, 50, 50));

        assertThat(Layout.under(root, 5, 5)).containsExactly(cover, leaf, inner, root);
        assertThat(Layout.under(root, 30, 5)).as("past the leaf the row is still under the cover").containsExactly(cover, inner, root);
        assertThat(Layout.under(root, 60, 5)).isEmpty();
    }

    @Test
    void a_rect_cut_by_another_keeps_only_what_both_cover() {
        assertThat(new Rect(0, 0, 10, 10).intersect(new Rect(5, 5, 10, 10))).isEqualTo(new Rect(5, 5, 5, 5));
        assertThat(new Rect(0, 0, 10, 10).intersect(new Rect(20, 20, 5, 5)).width()).isZero();
        assertThat(new Rect(0, 0, 10, 10).contains(9.5, 0)).isTrue();
        assertThat(new Rect(0, 0, 10, 10).contains(10, 0)).isFalse();
        assertThat(new Rect(0, 0, 100, 50).centered(20, 10)).isEqualTo(new Rect(40, 20, 20, 10));
    }
}
