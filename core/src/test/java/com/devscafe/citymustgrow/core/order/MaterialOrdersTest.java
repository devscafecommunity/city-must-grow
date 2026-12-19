package com.devscafe.citymustgrow.core.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.ItemGroups;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.economy.Payment;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.MarketTerms;
import com.devscafe.citymustgrow.core.trade.PriceList;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * A village that cannot gather a material its next building needs orders it with its emeralds
 * (decision village-progression §15): after watching for a few days, only what it cannot gather in
 * reach, priced on the market's curve with the merchant's markup, within a reserve and a week's caps.
 */
class MaterialOrdersTest {

    private static final ResourceId COBBLE = ResourceId.parse("cobblestone");
    private static final ResourceId COAL = ResourceId.parse("coal");
    private static final ResourceId OAK = ResourceId.parse("oak_log");
    private static final ResourceId BIRCH = ResourceId.parse("birch_log");
    private static final ResourceId SPRUCE = ResourceId.parse("spruce_log");
    private static final ResourceId EMERALD = Market.CURRENCY;
    private static final MaterialKey LOGS = MaterialKey.parse("#minecraft:logs");
    private static final MaterialKey COBBLE_KEY = MaterialKey.parse("minecraft:cobblestone");
    private static final MaterialKey COAL_KEY = MaterialKey.parse("minecraft:coal");
    private static final ItemGroups GROUPS = (group, item) -> group.path().equals("logs") && item.path().endsWith("_log");
    private static final Market MARKET = new Market(new PriceList(List.of(
            new TradeGood(COBBLE, 0.03, 256, 16), new TradeGood(COAL, 0.067, 128, 8),
            new TradeGood(OAK, 0.1, 128, 8), new TradeGood(SPRUCE, 0.1, 128, 8), new TradeGood(BIRCH, 0.09, 128, 8))),
            MarketTerms.DEFAULT);
    private static final OrderSettings SETTINGS = OrderSettings.DEFAULT;
    /** What the playtest village's chapel lacked: stone and coal it cannot get on a superflat world, logs it has. */
    private static final Map<MaterialKey, Long> CHAPEL = Map.of(LOGS, 20L, COBBLE_KEY, 100L, COAL_KEY, 3L);
    private static final long DAY = 10;

    private final OrderBook book = new OrderBook();
    private final MaterialOrders orders = new MaterialOrders(MARKET, GROUPS, SETTINGS);
    private final Village village = village(1, Map.of(SPRUCE, 30L, COBBLE, 24L, EMERALD, 486L));

    @Test
    void the_village_watches_for_its_patience_before_it_orders() {
        for (long day = DAY; day < DAY + SETTINGS.patienceDays(); day++) {
            assertThat(orders.run(book, village, CHAPEL, Map.of(), day)).as("day %d", day).isEmpty();
        }

        var order = orders.run(book, village, CHAPEL, Map.of(), DAY + SETTINGS.patienceDays()).orElseThrow();

        assertThat(order.goods()).containsExactlyEntriesOf(new TreeMap<>(Map.of(COAL, 3L, COBBLE, 76L)));
        assertThat(order.placedDay()).isEqualTo(DAY + 3);
        assertThat(order.arrivalDay()).isEqualTo(DAY + 3 + SETTINGS.travelDays());
        assertThat(village.stockpile().amount(EMERALD)).isEqualTo(486 - order.emeralds());
        assertThat(order.emeralds()).isPositive();
        assertThat(book.of(village.id())).containsExactly(order);
        assertThat(village.life().chronicle().entries()).extracting(entry -> entry.key() + "=" + entry.amount())
                .containsExactly(MaterialOrders.ORDERED + "=79");
    }

    @Test
    void the_order_is_priced_on_the_curve_with_the_merchants_markup_rising_with_the_weeks_units() {
        var order = watchedThenOrdered(village, CHAPEL);

        // Keys go in order (coal before cobblestone), and each lot pays the markup the week's units have reached with it.
        var coalCurve = new TradeGood(COAL, 0.067, 128, 8).curve(village.population(), 3);
        long coal = MARKET.orderCost(coalCurve, 0, 3, SETTINGS.markupBasisPoints() + SETTINGS.riseBasisPoints() * 3L / 512);
        var curve = new TradeGood(COBBLE, 0.03, 256, 16).curve(village.population(), 76);
        long cobble = MARKET.orderCost(curve, 24, 76, SETTINGS.markupBasisPoints() + SETTINGS.riseBasisPoints() * 79L / 512);
        assertThat(order.emeralds()).isEqualTo(cobble + coal);
    }

    @Test
    void a_big_order_costs_more_a_unit_than_a_small_one() {
        var small = watchedThenOrdered(village(2, Map.of(EMERALD, 500L)), Map.of(COBBLE_KEY, 50L));
        var big = watchedThenOrdered(village(3, Map.of(EMERALD, 500L)), Map.of(COBBLE_KEY, 500L));

        assertThat(small.goods()).containsEntry(COBBLE, 50L);
        assertThat(big.goods()).containsEntry(COBBLE, 500L);
        assertThat((double) big.emeralds() / 500).isGreaterThan((double) small.emeralds() / 50);
    }

    @Test
    void the_village_never_buys_what_it_gathers_in_reach() {
        orders.run(book, village, CHAPEL, Map.of(), DAY);
        village.stockpile().deposit(COBBLE, 40); // its miners bring 40 in three days: the 36 left come in under three more

        var order = orders.run(book, village, CHAPEL, Map.of(), DAY + 3).orElseThrow();

        assertThat(order.goods()).containsOnlyKeys(COAL);
    }

    @Test
    void a_slow_gatherer_buys_only_what_it_would_not_gather_in_reach() {
        var poor = new MaterialOrders(MARKET, GROUPS, new OrderSettings(true, 3, 10, 2, 32, 10_000, 10_000, 5_000, 10_000));
        var quarry = village(4, Map.of(EMERALD, 2_000L));
        poor.run(book, quarry, Map.of(COBBLE_KEY, 1_000L), Map.of(), DAY);
        quarry.stockpile().deposit(COBBLE, 30); // 10 a day: 100 more within the ten days of reach

        var order = poor.run(book, quarry, Map.of(COBBLE_KEY, 1_000L), Map.of(), DAY + 3).orElseThrow();

        assertThat(order.goods()).containsExactlyEntriesOf(Map.of(COBBLE, 870L));
    }

    @Test
    void what_is_already_on_the_way_is_not_ordered_again() {
        orders.run(book, village, CHAPEL, Map.of(COBBLE, 76L), DAY);

        var order = orders.run(book, village, CHAPEL, Map.of(COBBLE, 76L), DAY + 3).orElseThrow();

        assertThat(order.goods()).containsOnlyKeys(COAL);
        assertThat(orders.run(book, village, CHAPEL, Map.of(COBBLE, 76L), DAY + 4)).as("its own order is on the way").isEmpty();
    }

    @Test
    void what_neighbours_keep_sending_counts_as_within_reach() {
        orders.run(book, village, CHAPEL, Map.of(), DAY);

        // By day 13 a neighbour's caravan is bringing 50 of the 76 stones: the network reaches it, no merchant needed.
        var order = orders.run(book, village, CHAPEL, Map.of(COBBLE, 50L), DAY + 3).orElseThrow();

        assertThat(order.goods()).containsOnlyKeys(COAL);
    }

    @Test
    void a_tag_is_bought_as_its_cheapest_priced_member() {
        var order = watchedThenOrdered(village(5, Map.of(EMERALD, 200L)), Map.of(LOGS, 40L));

        assertThat(order.goods()).containsExactlyEntriesOf(Map.of(BIRCH, 40L));
    }

    @Test
    void a_material_without_a_price_is_never_ordered() {
        var bricks = Map.of(MaterialKey.parse("minecraft:stone_bricks"), 30L);

        assertThat(watched(village, bricks)).isEmpty();
    }

    @Test
    void the_village_keeps_its_reserve_of_emeralds() {
        var poor = village(6, Map.of(EMERALD, SETTINGS.reserveEmeralds() + 1));

        var order = watched(poor, Map.of(COBBLE_KEY, 500L)).orElseThrow();

        assertThat(order.emeralds()).isEqualTo(1);
        assertThat(order.goods().get(COBBLE)).isBetween(1L, 499L);
        assertThat(poor.stockpile().amount(EMERALD)).isEqualTo(SETTINGS.reserveEmeralds());
        var broke = village(7, Map.of(EMERALD, SETTINGS.reserveEmeralds()));
        assertThat(watched(broke, Map.of(COBBLE_KEY, 500L))).isEmpty();
    }

    @Test
    void a_week_buys_at_most_its_units_and_its_emeralds() {
        var rich = village(8, Map.of(EMERALD, 10_000L));
        var first = watchedThenOrdered(rich, Map.of(COBBLE_KEY, 2_000L));
        assertThat(first.goods()).containsEntry(COBBLE, SETTINGS.weeklyUnits());
        assertThat(orders.run(book, rich, Map.of(COBBLE_KEY, 2_000L), Map.of(), DAY + 4)).as("the week is spent").isEmpty();

        var nextWeek = orders.run(book, rich, Map.of(COBBLE_KEY, 2_000L), Map.of(), DAY + 3 + 7).orElseThrow();
        assertThat(nextWeek.goods()).containsEntry(COBBLE, SETTINGS.weeklyUnits());

        var coal = village(9, Map.of(EMERALD, 10_000L));
        var dear = new MaterialOrders(MARKET, GROUPS, new OrderSettings(true, 3, 10, 2, 32, 512, 5, 5_000, 10_000));
        dear.run(book, coal, Map.of(COAL_KEY, 400L), Map.of(), DAY);
        assertThat(dear.run(book, coal, Map.of(COAL_KEY, 400L), Map.of(), DAY + 3).orElseThrow().emeralds()).isLessThanOrEqualTo(5);
    }

    @Test
    void a_village_orders_at_most_once_a_day_unless_forced() {
        var poor = village(10, Map.of(EMERALD, SETTINGS.reserveEmeralds() + 1));
        var stone = Map.of(COBBLE_KEY, 500L);
        assertThat(watched(poor, stone)).isPresent();
        poor.stockpile().deposit(EMERALD, 100); // a player paid it the same day

        assertThat(orders.run(book, poor, stone, Map.of(), DAY + 3)).as("once a day").isEmpty();
        assertThat(orders.run(book, poor, stone, Map.of(), DAY + 4)).as("the next day").isPresent();
    }

    @Test
    void an_operator_may_force_an_order_without_waiting() {
        var order = orders.force(book, village, CHAPEL, Map.of(), DAY).orElseThrow();

        assertThat(order.goods()).containsOnlyKeys(COAL, COBBLE);
        assertThat(orders.force(book, village, CHAPEL, Map.of(), DAY)).as("all of it is on the way now").isEmpty();
    }

    @Test
    void nothing_wanted_forgets_what_it_was_watching() {
        orders.run(book, village, CHAPEL, Map.of(), DAY);
        assertThat(book.account(village.id()).watches()).containsOnlyKeys(COAL_KEY, COBBLE_KEY);

        orders.run(book, village, Map.of(), Map.of(), DAY + 1);

        assertThat(book.account(village.id()).watches()).isEmpty();
        assertThat(orders.run(book, village, CHAPEL, Map.of(), DAY + 3)).as("the watch starts again").isEmpty();
    }

    @Test
    void switched_off_the_village_orders_nothing_and_watches_nothing() {
        var off = new MaterialOrders(MARKET, GROUPS, SETTINGS.withEnabled(false));

        assertThat(off.force(book, village, CHAPEL, Map.of(), DAY)).isEmpty();
        assertThat(off.run(book, village, CHAPEL, Map.of(), DAY + 5)).isEmpty();
        assertThat(book.account(village.id())).isEqualTo(Account.NEW);
    }

    @Test
    void an_order_arrives_on_its_day_and_the_building_is_paid() {
        var order = watchedThenOrdered(village, CHAPEL);
        var villages = new TreeMap<VillageId, Village>(Map.of(village.id(), village));

        assertThat(MaterialOrders.deliver(book, villages, order.arrivalDay() - 1, due -> due.arrivalDay() <= order.arrivalDay() - 1))
                .isZero();
        assertThat(MaterialOrders.deliver(book, villages, order.arrivalDay(), due -> due.arrivalDay() <= order.arrivalDay()))
                .isEqualTo(1);

        assertThat(book.orders()).isEmpty();
        assertThat(Payment.canPay(village.stockpile(), CHAPEL, GROUPS)).isTrue();
        assertThat(village.life().chronicle().entries()).extracting(entry -> entry.key() + "=" + entry.amount())
                .containsExactly(MaterialOrders.ORDERED + "=79", MaterialOrders.ARRIVED + "=79");
    }

    @Test
    void an_order_for_a_village_that_is_gone_is_lost_on_the_road() {
        watchedThenOrdered(village, CHAPEL);

        assertThat(MaterialOrders.deliver(book, new TreeMap<>(), DAY + 10, due -> true)).isZero();
        assertThat(book.orders()).isEmpty();
    }

    @Test
    void the_book_keeps_everything_through_a_snapshot() {
        watchedThenOrdered(village, CHAPEL);
        orders.run(book, village(11, Map.of(EMERALD, 100L)), CHAPEL, Map.of(), DAY + 4);

        var restored = OrderBook.restore(book.snapshot());

        assertThat(restored.snapshot()).isEqualTo(book.snapshot());
        assertThat(restored.incoming(village.id())).containsEntry(COBBLE, 76L);
        restored.forget(village.id());
        assertThat(restored.of(village.id())).isEmpty();
        assertThat(restored.account(village.id())).isEqualTo(Account.NEW);
    }

    private Optional<MaterialOrder> watched(Village target, Map<MaterialKey, Long> wanted) {
        orders.run(book, target, wanted, Map.of(), DAY);
        return orders.run(book, target, wanted, Map.of(), DAY + SETTINGS.patienceDays());
    }

    private MaterialOrder watchedThenOrdered(Village target, Map<MaterialKey, Long> wanted) {
        return watched(target, wanted).orElseThrow();
    }

    private static Village village(long id, Map<ResourceId, Long> goods) {
        var village = Village.found(new VillageId(new UUID(19, id)), VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS),
                "Vale do Sol " + id, 42L, 0L);
        village.growPopulation(12);
        goods.forEach(village.stockpile()::deposit);
        return village;
    }
}
