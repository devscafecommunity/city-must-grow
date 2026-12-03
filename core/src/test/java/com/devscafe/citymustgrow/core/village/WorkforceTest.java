package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WorkforceTest {

    @Test
    void reassignment_replaces_the_previous_plan_and_drops_empty_jobs() {
        var workforce = new Workforce();
        workforce.assign(Map.of(ResourceId.parse("farmer"), 3, ResourceId.parse("mason"), 0));

        assertThat(workforce.assignments()).containsExactly(Map.entry(ResourceId.parse("farmer"), 3));
        assertThat(workforce.workers(ResourceId.parse("mason"))).isZero();
        assertThat(workforce.total()).isEqualTo(3);
    }

    @Test
    void negative_counts_are_rejected() {
        assertThatThrownBy(() -> new Workforce().assign(Map.of(ResourceId.parse("farmer"), -1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
