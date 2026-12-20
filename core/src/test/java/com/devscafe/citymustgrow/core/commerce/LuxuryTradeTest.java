package com.devscafe.citymustgrow.core.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.sim.DayContext;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** The goods of no use but their worth (decision comercios §3): made where they come from, used up where they do not. */
class LuxuryTradeTest {

    private static final ResourceId SILK = ResourceId.parse("citymustgrow:silk");
    private static final ResourceId FURS = ResourceId.parse("citymustgrow:furs");
    private static final LuxuryGoods GOODS = new LuxuryGoods(List.of(
            new LuxuryGood(SILK, EnumSet.of(Landscape.JUNGLE, Landscape.CHERRY), 0.1, 96),
            new LuxuryGood(FURS, EnumSet.of(Landscape.TAIGA), 0.1, 96)));

    private static Village village(Landscape landscape, int population) {
        var village = Village.found(new VillageId(new UUID(3, 4)), VillageSite.at(Position.ORIGIN, landscape), "Seda", 7L, 0L);
        village.growPopulation(population);
        village.updateHomes(40);
        return village;
    }

    private static void days(LuxuryTrade trade, Village village, long from, long to) {
        for (long day = from; day < to; day++) {
            trade.simulateDay(village, new DayContext(day, SimRandom.seeded(day)));
        }
    }

    @Test
    void a_village_makes_the_goods_of_its_landscape_a_tenth_a_villager_a_day() {
        var village = village(Landscape.JUNGLE, 20);
        days(new LuxuryTrade(GOODS, v -> true), village, 0, 10);

        // 20 villagers x 0.1 x 10 days, to the unit, and none of the taiga's furs.
        assertThat(village.stockpile().amount(SILK)).isEqualTo(20);
        assertThat(village.stockpile().amount(FURS)).isZero();
    }

    @Test
    void what_it_makes_stops_at_the_cap_and_is_never_used_up_at_home() {
        var village = village(Landscape.CHERRY, 30);
        days(new LuxuryTrade(GOODS, v -> true), village, 0, 400);

        assertThat(village.stockpile().amount(SILK)).isEqualTo(96);
    }

    @Test
    void what_it_bought_from_afar_is_used_up_slowly_but_surely() {
        var village = village(Landscape.PLAINS, 20);
        village.stockpile().deposit(SILK, 100);
        var trade = new LuxuryTrade(GOODS, v -> true);

        days(trade, village, 0, 1);
        // Two percent a day of a hundred.
        assertThat(village.stockpile().amount(SILK)).isEqualTo(98);
        days(trade, village, 1, 30);
        assertThat(village.stockpile().amount(SILK)).isBetween(40L, 70L);
        days(trade, village, 30, 300);
        // At least one a day while any is left: a market that bought too much is not stuck with it.
        assertThat(village.stockpile().amount(SILK)).isZero();
    }

    @Test
    void nobody_makes_anything_in_an_empty_village_or_with_the_system_off() {
        var empty = village(Landscape.JUNGLE, 0);
        days(new LuxuryTrade(GOODS, v -> true), empty, 0, 50);
        assertThat(empty.stockpile().amount(SILK)).isZero();

        var off = village(Landscape.PLAINS, 20);
        off.stockpile().deposit(SILK, 50);
        days(new LuxuryTrade(GOODS, v -> false), off, 0, 50);
        assertThat(off.stockpile().amount(SILK)).isEqualTo(50);
    }

    @Test
    void fractions_add_up_over_the_days_without_any_draw() {
        assertThat(LongStream.range(0, 10).map(day -> LuxuryTrade.share(0.7, day)).sum()).isEqualTo(7);
        assertThat(LongStream.range(0, 30).map(day -> LuxuryTrade.share(0.1, day)).sum()).isEqualTo(3);
        assertThat(LuxuryTrade.share(0, 4)).isZero();
        assertThat(LuxuryTrade.share(1, -1)).isZero();
    }

    @Test
    void the_shipped_table_gives_every_landscape_something_to_sell_and_something_to_want() {
        var table = LuxuryGoods.STANDARD;
        for (var landscape : Landscape.values()) {
            assertThat(table.madeIn(landscape)).as(landscape.name()).isNotEmpty();
            assertThat(table.wantedIn(landscape)).as(landscape.name()).hasSizeGreaterThanOrEqualTo(6);
        }
        assertThat(table.goods()).hasSizeGreaterThanOrEqualTo(10);
        assertThat(table.find(SILK)).map(LuxuryGood::origins).hasValueSatisfying(origins -> assertThat(origins).contains(Landscape.JUNGLE));
        assertThat(table.find(ResourceId.parse("minecraft:bread"))).isEmpty();
        assertThat(table.isFrom(SILK, Landscape.JUNGLE)).isTrue();
        assertThat(table.isFrom(SILK, Landscape.PLAINS)).isFalse();
        assertThat(table.isFrom(ResourceId.parse("minecraft:bread"), Landscape.PLAINS)).isFalse();
    }
}
