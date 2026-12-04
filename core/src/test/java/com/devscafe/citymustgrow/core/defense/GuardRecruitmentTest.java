package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Villages hire iron golems as guards, paying the iron they would be built from. */
class GuardRecruitmentTest {

    private final GuardRecruitment recruitment = GuardRecruitment.defaults();

    @Test
    void bigger_villages_want_more_guards_up_to_a_cap() {
        assertThat(recruitment.wanted(5)).isZero();
        assertThat(recruitment.wanted(6)).isEqualTo(1);
        assertThat(recruitment.wanted(12)).isEqualTo(2);
        assertThat(recruitment.wanted(100)).isEqualTo(GuardRecruitment.MAX_GUARDS);
    }

    @Test
    void a_short_handed_village_with_iron_hires_a_guard_and_pays_for_it() {
        var village = village(6, GuardRecruitment.IRON_COST + 1);

        assertThat(recruitment.tryHire(village, 0, Long.MAX_VALUE)).isTrue();
        assertThat(village.stockpile().amount(GuardRecruitment.IRON)).isEqualTo(1);
    }

    @Test
    void no_iron_no_guard() {
        var village = village(6, GuardRecruitment.IRON_COST - 1);

        assertThat(recruitment.tryHire(village, 0, Long.MAX_VALUE)).isFalse();
        assertThat(village.stockpile().amount(GuardRecruitment.IRON)).isEqualTo(GuardRecruitment.IRON_COST - 1);
    }

    @Test
    void a_village_with_enough_guards_keeps_its_iron() {
        var village = village(6, GuardRecruitment.IRON_COST);

        assertThat(recruitment.tryHire(village, 1, Long.MAX_VALUE)).isFalse();
        assertThat(village.stockpile().amount(GuardRecruitment.IRON)).isEqualTo(GuardRecruitment.IRON_COST);
    }

    @Test
    void at_most_one_guard_is_hired_per_day() {
        var village = village(12, 2 * GuardRecruitment.IRON_COST);

        assertThat(recruitment.tryHire(village, 0, GuardRecruitment.HIRE_COOLDOWN_TICKS - 1)).isFalse();
        assertThat(recruitment.tryHire(village, 0, GuardRecruitment.HIRE_COOLDOWN_TICKS)).isTrue();
    }

    private static Village village(int population, long iron) {
        var village = Village.found(new VillageId(new UUID(0, 1)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Guarda", 1L, 0L);
        village.growPopulation(population);
        village.stockpile().deposit(GuardRecruitment.IRON, iron);
        return village;
    }
}
