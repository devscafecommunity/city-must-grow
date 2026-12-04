package com.devscafe.citymustgrow.core.network;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.BREAD;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.CARROT;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.COBBLE;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.DIAMOND;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.ECONOMY;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.LOG;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.SETTINGS;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.needs;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Map;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

class TradeAgreementTest {

    private static final int BIG = 10_000;

    private static Map<ResourceId, Long> offer(Village from, Village to, Map<ResourceId, Long> incoming, int capacity) {
        return TradeAgreement.offer(from, to, incoming, needs(), capacity);
    }

    private static long foodReserve(Village village) {
        return SETTINGS.foodKeepDays() * ECONOMY.diet().dailyNeed(village.population());
    }

    @Test
    void surplus_bread_covers_the_hungry_neighbours_shortfall_and_no_more() {
        var rich = village(1, 0, 2, Map.of(BREAD, 200L));
        var hungry = village(2, 100, 10, Map.of());
        long shortfall = SETTINGS.foodWantDays() * ECONOMY.diet().dailyNeed(10);

        var goods = offer(rich, hungry, Map.of(), BIG);

        assertThat(goods).containsOnlyKeys(BREAD);
        assertThat(goods.get(BREAD) * 4).isBetween(shortfall, shortfall + 3);
    }

    @Test
    void a_village_keeps_its_own_food_reserve() {
        var rich = village(1, 0, 10, Map.of());
        rich.stockpile().deposit(BREAD, foodReserve(rich) / 4 + 2);
        var hungry = village(2, 100, 10, Map.of());

        assertThat(offer(rich, hungry, Map.of(), BIG)).containsEntry(BREAD, 2L);
    }

    @Test
    void a_village_without_surplus_sends_nothing() {
        var poor = village(1, 0, 10, Map.of(BREAD, 10L));
        var hungry = village(2, 100, 10, Map.of());

        assertThat(offer(poor, hungry, Map.of(), BIG)).isEmpty();
    }

    @Test
    void goods_already_on_their_way_count_against_the_shortfall() {
        var rich = village(1, 0, 2, Map.of(BREAD, 200L));
        var hungry = village(2, 100, 10, Map.of());
        long shortfall = SETTINGS.foodWantDays() * ECONOMY.diet().dailyNeed(10);

        assertThat(offer(rich, hungry, Map.of(BREAD, shortfall / 4), BIG)).isEmpty();
    }

    @Test
    void the_caravan_carries_at_most_its_capacity() {
        var rich = village(1, 0, 0, Map.of(BREAD, 500L, LOG, 500L));
        var hungry = village(2, 100, 50, Map.of());

        var goods = offer(rich, hungry, Map.of(), 7);

        assertThat(goods.values().stream().mapToLong(Long::longValue).sum()).isEqualTo(7);
    }

    @Test
    void most_nutritious_food_travels_first() {
        var rich = village(1, 0, 0, Map.of(BREAD, 100L, CARROT, 100L));
        var hungry = village(2, 100, 2, Map.of());

        assertThat(offer(rich, hungry, Map.of(), BIG)).containsOnlyKeys(BREAD);
    }

    @Test
    void spare_materials_go_to_a_neighbour_that_lacks_them() {
        var quarry = village(1, 0, 0, Map.of(COBBLE, (long) SETTINGS.materialKeep() + 100));
        var builder = village(2, 100, 0, Map.of(COBBLE, 10L));

        assertThat(offer(quarry, builder, Map.of(), BIG)).containsExactlyEntriesOf(
                Map.of(COBBLE, (long) SETTINGS.materialWant() - 10));
    }

    @Test
    void goods_outside_the_economy_are_never_traded() {
        var rich = village(1, 0, 0, Map.of(DIAMOND, 1_000L));
        var poor = village(2, 100, 0, Map.of());

        assertThat(offer(rich, poor, Map.of(), BIG)).isEmpty();
    }

    @Property(tries = 300)
    void a_village_never_sends_what_it_needs(
            @ForAll @IntRange(max = 40) int population, @ForAll @IntRange(max = 400) int bread,
            @ForAll @IntRange(max = 400) int carrots, @ForAll @IntRange(max = 300) int logs,
            @ForAll @IntRange(max = 40) int neighbourPopulation, @ForAll @IntRange(min = 1, max = 500) int capacity) {
        var from = village(1, 0, population, Map.of(BREAD, (long) bread, CARROT, (long) carrots, LOG, (long) logs));
        var to = village(2, 100, neighbourPopulation, Map.of());
        long nutritionBefore = ECONOMY.diet().nutritionIn(from.stockpile());

        var goods = offer(from, to, Map.of(), capacity);
        goods.forEach((good, n) -> from.stockpile().withdrawUpTo(good, n));

        assertThat(goods.values().stream().mapToLong(Long::longValue).sum()).isLessThanOrEqualTo(capacity);
        if (goods.containsKey(BREAD) || goods.containsKey(CARROT)) {
            assertThat(ECONOMY.diet().nutritionIn(from.stockpile())).isGreaterThanOrEqualTo(foodReserve(from));
        } else {
            assertThat(ECONOMY.diet().nutritionIn(from.stockpile())).isEqualTo(nutritionBefore);
        }
        if (goods.containsKey(LOG)) {
            assertThat(from.stockpile().amount(LOG)).isGreaterThanOrEqualTo(SETTINGS.materialKeep());
        }
    }
}
