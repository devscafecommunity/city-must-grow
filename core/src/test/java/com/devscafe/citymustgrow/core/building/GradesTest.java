package com.devscafe.citymustgrow.core.building;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import org.junit.jupiter.api.Test;

class GradesTest {

    private static final ResourceId FORGE = ResourceId.parse("citymustgrow:forge");
    private static final ResourceId FORGE_2 = ResourceId.parse("citymustgrow:forge_2");
    private static final ResourceId FORGE_3 = ResourceId.parse("citymustgrow:forge_3");

    @Test
    void a_building_named_after_a_grade_is_that_grade_of_its_family() {
        assertThat(Grades.grade(FORGE)).isEqualTo(1);
        assertThat(Grades.grade(FORGE_3)).isEqualTo(3);
        assertThat(Grades.family(FORGE_3)).isEqualTo(FORGE);
        assertThat(Grades.family(FORGE)).isEqualTo(FORGE);
        assertThat(Grades.of(FORGE, 2)).isEqualTo(FORGE_2);
        assertThat(Grades.of(FORGE, 1)).isEqualTo(FORGE);
    }

    @Test
    void a_name_that_only_looks_like_a_grade_is_none() {
        var builders = ResourceId.parse("citymustgrow:builders_workshop");
        assertThat(Grades.grade(builders)).isEqualTo(1);
        assertThat(Grades.family(builders)).isEqualTo(builders);
        assertThat(Grades.grade(ResourceId.parse("citymustgrow:wall_01"))).isEqualTo(1);
        assertThat(Grades.grade(ResourceId.parse("citymustgrow:tower_1"))).isEqualTo(1);
    }

    @Test
    void a_higher_grade_counts_for_the_lower_ones_and_not_the_other_way() {
        assertThat(Grades.counts(FORGE_3, FORGE)).isTrue();
        assertThat(Grades.counts(FORGE_3, FORGE_2)).isTrue();
        assertThat(Grades.counts(FORGE_2, FORGE_3)).isFalse();
        assertThat(Grades.counts(FORGE, FORGE)).isTrue();
        assertThat(Grades.counts(ResourceId.parse("citymustgrow:mason_3"), FORGE)).isFalse();
    }
}
