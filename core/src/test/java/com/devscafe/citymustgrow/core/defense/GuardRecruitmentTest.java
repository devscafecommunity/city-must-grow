package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.defense.GuardRecruitment.Price;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Villages hire guards: the first one for free, then with iron or, failing that, emeralds. */
class GuardRecruitmentTest {

    private final GuardRecruitment recruitment = GuardRecruitment.defaults();

    @Test
    void a_settled_village_keeps_a_guard_on_each_round_and_hires_more_only_while_its_needs_ask() {
        assertThat(recruitment.garrison(1)).isZero();
        assertThat(recruitment.garrison(GuardRecruitment.SETTLED_POPULATION)).isEqualTo(1);
        assertThat(recruitment.garrison(2 * GuardTactics.ROUND_GUARDS)).isEqualTo(GuardTactics.ROUND_GUARDS);
        assertThat(recruitment.wanted(100, GuardTactics.ROUND_GUARDS, false)).isEqualTo(GuardTactics.ROUND_GUARDS);
        assertThat(recruitment.wanted(100, GuardTactics.ROUND_GUARDS, true)).isEqualTo(GuardTactics.ROUND_GUARDS + 1);
        assertThat(recruitment.wanted(100, GuardRecruitment.MAX_GUARDS, true)).isEqualTo(GuardRecruitment.MAX_GUARDS);
    }

    @Test
    void guards_come_from_the_people_so_at_most_half_of_them_serve() {
        assertThat(recruitment.serving(5)).isEqualTo(2);
        assertThat(recruitment.serving(100)).isEqualTo(GuardRecruitment.MAX_GUARDS);
        assertThat(recruitment.wanted(4, 2, true)).isEqualTo(2);
        var village = village(4, 2 * GuardRecruitment.IRON_COST, 0);

        assertThat(recruitment.tryHire(village, 2, () -> true, Long.MAX_VALUE, true)).isEmpty();
        assertThat(village.stockpile().amount(GuardRecruitment.IRON)).isEqualTo(2 * GuardRecruitment.IRON_COST);
    }

    @Test
    void past_the_garrison_guards_need_a_strategists_table_and_the_level_bounds_them() {
        assertThat(recruitment.cap(20, 1, false)).isEqualTo(GuardTactics.ROUND_GUARDS);
        assertThat(recruitment.cap(20, 1, true)).isEqualTo(4);
        assertThat(recruitment.cap(20, 3, true)).isEqualTo(6);
        assertThat(recruitment.cap(20, 6, true)).isEqualTo(GuardRecruitment.MAX_GUARDS);
        assertThat(recruitment.cap(6, 6, true)).isEqualTo(3);
        var village = village(12, 2 * GuardRecruitment.IRON_COST, 0);

        assertThat(recruitment.tryHire(village, GuardTactics.ROUND_GUARDS, () -> true, Long.MAX_VALUE, true, false)).isEmpty();
        assertThat(recruitment.tryHire(village, GuardTactics.ROUND_GUARDS, () -> true, Long.MAX_VALUE, true, true)).isPresent();
    }

    @Test
    void a_commanders_leadership_raises_the_tables_cap_but_never_past_half_the_people() {
        // Decision ficha-do-jogador §4: the commander's perks add guards to the level's and the most's caps.
        assertThat(recruitment.cap(20, 1, true, 0)).isEqualTo(recruitment.cap(20, 1, true));
        assertThat(recruitment.cap(20, 1, true, 1)).isEqualTo(5);
        assertThat(recruitment.cap(20, 6, true, 2)).isEqualTo(10);
        assertThat(recruitment.cap(30, 6, true, 4)).isEqualTo(12);
        assertThat(recruitment.cap(12, 6, true, 2)).isEqualTo(6);
        // Without a table there is no one to command: only the garrison.
        assertThat(recruitment.cap(20, 1, false, 2)).isEqualTo(GuardTactics.ROUND_GUARDS);
        assertThat(recruitment.serving(100, 2)).isEqualTo(GuardRecruitment.MAX_GUARDS + 2);
        assertThat(recruitment.serving(6, 2)).isEqualTo(3);
        assertThat(recruitment.serving(1, 2)).isZero();
        var village = village(12, 2 * GuardRecruitment.IRON_COST, 0);

        assertThat(recruitment.tryHire(village, 4, () -> true, Long.MAX_VALUE, true, true, 0)).isEmpty();
        assertThat(recruitment.tryHire(village, 4, () -> true, Long.MAX_VALUE, true, true, 1)).isPresent();
    }

    @Test
    void a_guard_beyond_the_garrison_is_hired_only_while_the_needs_ask_for_more() {
        var village = village(12, 2 * GuardRecruitment.IRON_COST, 0);

        assertThat(recruitment.tryHire(village, GuardTactics.ROUND_GUARDS, () -> false, Long.MAX_VALUE, true)).isEmpty();
        assertThat(recruitment.tryHire(village, GuardTactics.ROUND_GUARDS, () -> true, Long.MAX_VALUE, true))
                .hasValue(new Price(GuardRecruitment.IRON, GuardRecruitment.IRON_COST));
        assertThat(recruitment.tryHire(village, GuardRecruitment.MAX_GUARDS, () -> true, Long.MAX_VALUE, true)).isEmpty();
    }

    @Test
    void the_needs_are_not_asked_while_the_garrison_is_short_or_the_hiring_pace_forbids() {
        var village = village(12, 2 * GuardRecruitment.IRON_COST, 0);
        java.util.function.BooleanSupplier never = () -> {
            throw new AssertionError("the needs should not be asked");
        };

        assertThat(recruitment.tryHire(village, 1, never, Long.MAX_VALUE, true)).isPresent();
        assertThat(recruitment.tryHire(village, GuardTactics.ROUND_GUARDS, never, 0, true)).isEmpty();
    }

    @Test
    void the_first_guard_is_raised_for_free_even_by_a_village_without_iron() {
        var village = village(3, 0, 0);

        assertThat(recruitment.tryHire(village, 0, () -> false, Long.MAX_VALUE, false))
                .hasValue(new Price(GuardRecruitment.IRON, 0));
    }

    @Test
    void later_guards_are_paid_with_iron_first() {
        var village = village(12, GuardRecruitment.IRON_COST + 1, 50);

        assertThat(recruitment.tryHire(village, 1, () -> false, Long.MAX_VALUE, true))
                .hasValue(new Price(GuardRecruitment.IRON, GuardRecruitment.IRON_COST));
        assertThat(village.stockpile().amount(GuardRecruitment.IRON)).isEqualTo(1);
        assertThat(village.stockpile().amount(GuardRecruitment.EMERALD)).isEqualTo(50);
    }

    @Test
    void without_iron_the_treasury_pays_in_emeralds() {
        var village = village(12, 0, GuardRecruitment.EMERALD_COST);

        assertThat(recruitment.tryHire(village, 1, () -> false, Long.MAX_VALUE, true))
                .hasValue(new Price(GuardRecruitment.EMERALD, GuardRecruitment.EMERALD_COST));
        assertThat(village.stockpile().amount(GuardRecruitment.EMERALD)).isZero();
    }

    @Test
    void no_iron_nor_emeralds_no_guard() {
        var village = village(12, GuardRecruitment.IRON_COST - 1, GuardRecruitment.EMERALD_COST - 1);

        assertThat(recruitment.tryHire(village, 1, () -> false, Long.MAX_VALUE, true)).isEmpty();
        assertThat(village.stockpile().amount(GuardRecruitment.IRON)).isEqualTo(GuardRecruitment.IRON_COST - 1);
    }

    @Test
    void a_village_with_enough_guards_keeps_its_iron() {
        var village = village(6, GuardRecruitment.IRON_COST, 0);

        assertThat(recruitment.tryHire(village, GuardTactics.ROUND_GUARDS, () -> false, Long.MAX_VALUE, true)).isEmpty();
        assertThat(village.stockpile().amount(GuardRecruitment.IRON)).isEqualTo(GuardRecruitment.IRON_COST);
    }

    @Test
    void at_most_one_guard_is_hired_per_day() {
        var village = village(12, 2 * GuardRecruitment.IRON_COST, 0);

        assertThat(recruitment.tryHire(village, 0, () -> false, GuardRecruitment.HIRE_COOLDOWN_TICKS - 1, true)).isEmpty();
        assertThat(recruitment.tryHire(village, 0, () -> false, GuardRecruitment.HIRE_COOLDOWN_TICKS, true)).isPresent();
    }

    private static Village village(int population, long iron, long emeralds) {
        var village = Village.found(new VillageId(new UUID(0, 1)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Guarda", 1L, 0L);
        village.growPopulation(population);
        village.stockpile().deposit(GuardRecruitment.IRON, iron);
        village.stockpile().deposit(GuardRecruitment.EMERALD, emeralds);
        return village;
    }

    @org.junit.jupiter.api.Test
    void guards_take_turns_as_soldier_archer_soldier_heavy() {
        var recruitment = GuardRecruitment.defaults();

        org.assertj.core.api.Assertions.assertThat(java.util.stream.IntStream.range(0, 5).mapToObj(recruitment::personaFor).toList())
                .containsExactly(GuardRecruitment.GUARD_PERSONA, GuardRecruitment.ARCHER_PERSONA,
                        GuardRecruitment.GUARD_PERSONA, GuardRecruitment.HEAVY_PERSONA, GuardRecruitment.GUARD_PERSONA);
    }

    @org.junit.jupiter.api.Test
    void a_custom_guard_persona_is_the_only_archetype() {
        var custom = com.devscafe.citymustgrow.api.ResourceId.parse("mymod:knight");
        var recruitment = new GuardRecruitment(GuardRecruitment.defaults().prices(), 3, 100, custom);

        org.assertj.core.api.Assertions.assertThat(recruitment.personaFor(1)).isEqualTo(custom);
    }

    /** Any troop may be hired outright for emeralds: a cheap recruit, a dearer archer, the dearest heavy guard. */
    @Test
    void every_archetype_has_its_own_emerald_price_a_veteran_costs_more_than_a_recruit() {
        assertThat(GuardRecruitment.emeraldPrice(GuardRecruitment.GUARD_PERSONA)).isPositive();
        assertThat(GuardRecruitment.emeraldPrice(GuardRecruitment.ARCHER_PERSONA))
                .as("an archer is a dearer hire than a plain recruit")
                .isGreaterThan(GuardRecruitment.emeraldPrice(GuardRecruitment.GUARD_PERSONA));
        assertThat(GuardRecruitment.emeraldPrice(GuardRecruitment.HEAVY_PERSONA))
                .as("the heavy guard is the dearest of all")
                .isGreaterThan(GuardRecruitment.emeraldPrice(GuardRecruitment.ARCHER_PERSONA));
        assertThat(GuardRecruitment.emeraldPrice(com.devscafe.citymustgrow.api.ResourceId.parse("mymod:unknown")))
                .as("an archetype with no price of its own costs a plain recruit's")
                .isEqualTo(GuardRecruitment.emeraldPrice(GuardRecruitment.GUARD_PERSONA));
    }
}
