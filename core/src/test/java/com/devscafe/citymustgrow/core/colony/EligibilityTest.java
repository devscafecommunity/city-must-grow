package com.devscafe.citymustgrow.core.colony;

import static com.devscafe.citymustgrow.core.colony.Eligibility.Verdict.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EligibilityTest {

    private static final VillageId ROOT = new VillageId(new UUID(1, 1));
    private static final ColonySettings ON = ColonySettings.DEFAULT.withEnabled(true);

    private static Eligibility.Facts ready() {
        return new Eligibility.Facts(Optional.of(Lineage.rootedAt(ROOT)), false, false, 1, 1, 0, 20, 10, 2,
                OptionalLong.empty(), 100);
    }


    @Test
    void a_ready_village_may_search() {
        assertThat(Eligibility.of(ON, ready())).isEqualTo(GO);
    }

    @Test
    void colonization_is_off_by_default() {
        assertThat(Eligibility.of(ColonySettings.DEFAULT, ready())).isEqualTo(DISABLED);
    }

    @Test
    void a_natural_village_has_no_line() {
        var facts = new Eligibility.Facts(Optional.empty(), false, false, 0, 0, 0, 20, 10, 2, OptionalLong.empty(), 100);
        assertThat(Eligibility.of(ON, facts)).isEqualTo(NO_LINEAGE);
    }

    @Test
    void a_contacted_line_stops_for_good() {
        var f = ready();
        assertThat(Eligibility.of(ON, new Eligibility.Facts(f.lineage(), true, false, 1, 1, 0, 20, 10, 2,
                OptionalLong.empty(), 100))).isEqualTo(CONTACTED);
    }

    @Test
    void one_process_at_a_time() {
        var f = ready();
        assertThat(Eligibility.of(ON, new Eligibility.Facts(f.lineage(), false, true, 1, 1, 0, 20, 10, 2,
                OptionalLong.empty(), 100))).isEqualTo(PROCESS_ACTIVE);
    }

    @Test
    void the_budgets_and_the_children_cap_hold() {
        var f = ready();
        assertThat(Eligibility.of(ON, new Eligibility.Facts(f.lineage(), false, false, ON.lineageBudget(), 1, 0, 20, 10,
                2, OptionalLong.empty(), 100))).isEqualTo(LINEAGE_FULL);
        assertThat(Eligibility.of(ON, new Eligibility.Facts(f.lineage(), false, false, 1, ON.regionBudget(), 0, 20, 10,
                2, OptionalLong.empty(), 100))).isEqualTo(REGION_FULL);
        assertThat(Eligibility.of(ON, new Eligibility.Facts(f.lineage(), false, false, 1, 1, ON.maxChildren(), 20, 10,
                2, OptionalLong.empty(), 100))).isEqualTo(TOO_MANY_COLONIES);
    }

    @Test
    void the_world_and_a_line_have_a_pace() {
        var f = ready();
        var capped = ON.withPace(new ColonySettings.Pace(3, 0, 5, 5));
        assertThat(Eligibility.of(capped, new Eligibility.Facts(f.lineage(), false, false, 1, 1, 0, 20, 10, true, 2,
                OptionalLong.empty(), 100, 3, OptionalLong.empty()))).isEqualTo(WORLD_FULL);
        assertThat(Eligibility.of(capped, new Eligibility.Facts(f.lineage(), false, false, 1, 1, 0, 20, 10, true, 2,
                OptionalLong.empty(), 100, 2, OptionalLong.of(96)))).isEqualTo(FOUNDING_COOLDOWN);
        assertThat(Eligibility.of(capped, new Eligibility.Facts(f.lineage(), false, false, 1, 1, 0, 20, 10, true, 2,
                OptionalLong.empty(), 100, 2, OptionalLong.of(95)))).isEqualTo(GO);
    }

    @Test
    void a_village_rests_between_searches() {
        var f = ready();
        int cooldown = ON.base().cooldownDays();
        assertThat(Eligibility.of(ON, new Eligibility.Facts(f.lineage(), false, false, 1, 1, 0, 20, 10, 2,
                OptionalLong.of(100 - cooldown + 1), 100))).isEqualTo(COOLDOWN);
        assertThat(Eligibility.of(ON, new Eligibility.Facts(f.lineage(), false, false, 1, 1, 0, 20, 10, 2,
                OptionalLong.of(100 - cooldown), 100))).isEqualTo(GO);
    }

    @Test
    void the_origin_keeps_its_minimum_after_sending_settlers() {
        var f = ready();
        int enough = ON.base().population();
        // Plenty by the requirement, but sending the settlers would leave fewer than the origin's minimum.
        var strict = new ColonySettings(true, 512, 2, 8, 1024, 4, 2, 4, enough, ON.base(), ON.step(), ON.site(),
                32, 128, 480, 64);
        assertThat(Eligibility.of(strict, new Eligibility.Facts(f.lineage(), false, false, 1, 1, 0, enough, 10, 2,
                OptionalLong.empty(), 100))).isEqualTo(TOO_FEW_VILLAGERS);
        assertThat(Eligibility.of(ON, new Eligibility.Facts(f.lineage(), false, false, 1, 1, 0, enough - 1, 10, 2,
                OptionalLong.empty(), 100))).isEqualTo(TOO_FEW_VILLAGERS);
    }

    @Test
    void food_and_a_cartographer_of_enough_level_are_needed() {
        var f = ready();
        assertThat(Eligibility.of(ON, new Eligibility.Facts(f.lineage(), false, false, 1, 1, 0, 20,
                ON.base().foodDays() - 1, 2, OptionalLong.empty(), 100))).isEqualTo(TOO_LITTLE_FOOD);
        assertThat(Eligibility.of(ON, new Eligibility.Facts(f.lineage(), false, false, 1, 1, 0, 20, 10, 1,
                OptionalLong.empty(), 100))).isEqualTo(NO_CARTOGRAPHER);
    }

    @Test
    void a_third_generation_village_needs_more() {
        var third = new Eligibility.Facts(Optional.of(new Lineage(ROOT, 2, Optional.of(ROOT))), false, false, 3, 1, 0,
                ON.base().population(), 10, 2, OptionalLong.empty(), 100);
        assertThat(Eligibility.of(ON, third)).isEqualTo(TOO_FEW_VILLAGERS);
    }
}
