package com.devscafe.citymustgrow.core.colony;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LineageTest {

    private static final VillageId ROOT = new VillageId(new UUID(1, 1));
    private static final VillageId CHILD = new VillageId(new UUID(1, 2));

    @Test
    void a_root_is_generation_a_and_its_colonies_follow_the_alphabet() {
        var root = Lineage.rootedAt(ROOT);
        var colony = root.colonyOf(ROOT);
        var grandColony = colony.colonyOf(CHILD);

        assertThat(root.letter()).isEqualTo("A");
        assertThat(colony.letter()).isEqualTo("B");
        assertThat(grandColony.letter()).isEqualTo("C");
        assertThat(grandColony.root()).isEqualTo(ROOT);
        assertThat(grandColony.parent()).contains(CHILD);
    }

    @Test
    void letters_go_on_past_z() {
        assertThat(new Lineage(ROOT, 25, Optional.of(CHILD)).letter()).isEqualTo("Z");
        assertThat(new Lineage(ROOT, 26, Optional.of(CHILD)).letter()).isEqualTo("AA");
        assertThat(new Lineage(ROOT, 27, Optional.of(CHILD)).letter()).isEqualTo("AB");
    }

    @Test
    void only_a_root_has_no_parent() {
        assertThatThrownBy(() -> new Lineage(ROOT, 0, Optional.of(CHILD))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Lineage(ROOT, 1, Optional.empty())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_book_counts_lines_and_colonies_and_forgets_dissolved_villages() {
        var book = new ColonyBook();
        book.enroll(ROOT);
        book.adopt(CHILD, ROOT);

        assertThat(book.members(ROOT)).isEqualTo(2);
        assertThat(book.childrenOf(ROOT)).isEqualTo(1);
        book.forget(CHILD);
        assertThat(book.members(ROOT)).isEqualTo(1);
        assertThat(book.childrenOf(ROOT)).isZero();
        assertThatThrownBy(() -> book.adopt(ROOT, CHILD)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_book_survives_a_round_trip_through_its_state() {
        var book = new ColonyBook();
        book.enroll(ROOT);
        book.adopt(CHILD, ROOT);
        book.contact(ROOT);
        book.put(CHILD, ColonyBook.Process.started(3).tried(Optional.empty()));
        book.end(ROOT, 9);

        assertThat(ColonyBook.restore(book.state()).state()).isEqualTo(book.state());
    }
}
