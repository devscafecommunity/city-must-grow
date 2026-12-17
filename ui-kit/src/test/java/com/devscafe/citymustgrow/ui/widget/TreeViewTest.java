package com.devscafe.citymustgrow.ui.widget;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TreeViewTest {

    private static TreeView.Entry entry(String id, int column, String parent) {
        return new TreeView.Entry(id, column, Optional.ofNullable(parent), () -> null, TreeView.State.OPEN, Optional.empty(),
                List.of());
    }

    @Test
    void a_chain_keeps_to_one_row_and_no_other_node_stands_on_its_line() {
        // house (0) → improved (1) → two storeys (3): the line crosses column 2 on the chain's row.
        var spots = TreeView.place(4, List.of(entry("farm", 0, null), entry("house", 0, null), entry("improved", 1, "house"),
                entry("tower", 2, null), entry("two_storeys", 3, "improved")));

        int row = spots.get("house").row();
        assertThat(spots.get("improved")).isEqualTo(new TreeView.Spot(1, row));
        assertThat(spots.get("two_storeys")).isEqualTo(new TreeView.Spot(3, row));
        assertThat(spots.get("tower").row()).isNotEqualTo(row);
        assertThat(spots.get("farm")).isNotEqualTo(spots.get("house"));
    }

    @Test
    void a_node_with_two_children_sends_the_second_to_a_row_of_its_own() {
        var spots = TreeView.place(2, List.of(entry("chapel", 0, null), entry("church", 1, "chapel"),
                entry("abbey", 1, "chapel")));

        assertThat(spots.get("church").row()).isEqualTo(spots.get("chapel").row());
        assertThat(spots.get("abbey").row()).isNotEqualTo(spots.get("church").row());
        assertThat(spots.get("abbey").column()).isEqualTo(1);
    }

    @Test
    void nodes_on_their_own_fill_their_column_from_the_top_and_every_node_has_a_spot_of_its_own() {
        var entries = List.of(entry("a", 0, null), entry("b", 0, null), entry("c", 1, null), entry("d", 1, "missing"),
                entry("e", 9, null));
        var spots = TreeView.place(2, entries);

        assertThat(spots.get("a")).isEqualTo(new TreeView.Spot(0, 0));
        assertThat(spots.get("b")).isEqualTo(new TreeView.Spot(0, 1));
        assertThat(spots.get("c")).isEqualTo(new TreeView.Spot(1, 0));
        // A parent not in the tree is no link; a column past the last is the last.
        assertThat(spots.get("d")).isEqualTo(new TreeView.Spot(1, 1));
        assertThat(spots.get("e")).isEqualTo(new TreeView.Spot(1, 2));
        assertThat(spots.values()).doesNotHaveDuplicates();
    }
}
