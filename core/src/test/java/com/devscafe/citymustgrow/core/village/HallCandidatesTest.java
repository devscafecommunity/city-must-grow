package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HallCandidatesTest {

    @Test
    void the_big_two_story_house_is_the_best_hall() {
        assertThat(HallCandidates.rank("village/plains/houses/plains_big_house_1")).hasValue(0);
        assertThat(HallCandidates.rank("village/plains/houses/plains_medium_house_2")).hasValue(2);
        assertThat(HallCandidates.rank("village/taiga/houses/taiga_medium_house_1")).hasValue(0);
    }

    @Test
    void workshops_temples_and_huts_are_never_the_hall() {
        assertThat(HallCandidates.rank("village/plains/houses/plains_weaponsmith_1")).isEmpty();
        assertThat(HallCandidates.rank("village/plains/houses/plains_tool_smith_1")).isEmpty();
        assertThat(HallCandidates.rank("village/desert/houses/desert_temple_1")).isEmpty();
        assertThat(HallCandidates.rank("village/snowy/houses/snowy_small_house_3")).isEmpty();
    }

    @Test
    void zombie_villages_count_and_other_structures_do_not() {
        assertThat(HallCandidates.rank("village/savanna/zombie/houses/savanna_medium_house_1")).hasValue(0);
        assertThat(HallCandidates.rank("somepack/plains_big_house_1")).isEmpty();
    }
}
