package com.devscafe.citymustgrow.core.economy;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.MaterialKey.Item;
import com.devscafe.citymustgrow.core.economy.MaterialKey.Tag;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MaterialCostsTest {

    private static final ResourceId PLANKS = ResourceId.parse("oak_planks");
    private static final ResourceId STAIRS = ResourceId.parse("oak_stairs");
    private static final ResourceId COBBLE = ResourceId.parse("cobblestone");
    private static final ResourceId GLASS = ResourceId.parse("glass_pane");
    private static final MaterialKey LOGS = new Tag(ResourceId.parse("logs"));
    private static final MaterialKey COBBLESTONE = new Item(COBBLE);
    private static final ItemGroups GROUPS = (group, item) -> group.path().equals("logs") && item.path().endsWith("_log");

    private final MaterialCosts costs = new MaterialCosts(Map.of(
            PLANKS, Map.of(LOGS, 0.25),
            STAIRS, Map.of(LOGS, 0.375),
            COBBLE, Map.of(COBBLESTONE, 1.0)));

    @Test
    void sums_and_rounds_up_the_raw_cost_of_a_bill_of_items() {
        var cost = costs.costOf(Map.of(PLANKS, 33L, STAIRS, 49L, COBBLE, 43L, GLASS, 3L));

        assertThat(cost).containsExactlyInAnyOrderEntriesOf(Map.of(LOGS, 27L, COBBLESTONE, 43L));
    }

    @Test
    void tag_costs_are_paid_with_any_member_largest_stock_first() {
        var stock = new Stockpile();
        stock.deposit(ResourceId.parse("birch_log"), 10);
        stock.deposit(ResourceId.parse("oak_log"), 4);
        stock.deposit(COBBLE, 5);

        boolean paid = Payment.tryPay(stock, Map.of(LOGS, 12L, COBBLESTONE, 5L), GROUPS);

        assertThat(paid).isTrue();
        assertThat(stock.amount(ResourceId.parse("birch_log"))).isZero();
        assertThat(stock.amount(ResourceId.parse("oak_log"))).isEqualTo(2);
        assertThat(stock.amount(COBBLE)).isZero();
    }

    @Test
    void stone_the_mason_cut_pays_for_twice_its_cobblestone_first() {
        var stock = new Stockpile();
        stock.deposit(Payment.CUT_STONE, 3);
        stock.deposit(COBBLE, 10);

        boolean paid = Payment.tryPay(stock, Map.of(COBBLESTONE, 7L), GROUPS);

        // Three cut blocks do the work of six; the seventh is rough.
        assertThat(paid).isTrue();
        assertThat(stock.amount(Payment.CUT_STONE)).isZero();
        assertThat(stock.amount(COBBLE)).isEqualTo(9);
    }

    @Test
    void cut_stone_alone_pays_for_cobblestone() {
        var stock = new Stockpile();
        stock.deposit(Payment.CUT_STONE, 5);

        assertThat(Payment.tryPay(stock, Map.of(COBBLESTONE, 10L), GROUPS)).isTrue();
        assertThat(stock.amount(Payment.CUT_STONE)).isZero();
        assertThat(Payment.canPay(stock, Map.of(COBBLESTONE, 1L), GROUPS)).isFalse();
    }

    @Test
    void payment_is_all_or_nothing() {
        var stock = new Stockpile();
        stock.deposit(ResourceId.parse("oak_log"), 30);
        stock.deposit(COBBLE, 4);

        boolean paid = Payment.tryPay(stock, Map.of(LOGS, 12L, COBBLESTONE, 5L), GROUPS);

        assertThat(paid).isFalse();
        assertThat(stock.amount(ResourceId.parse("oak_log"))).isEqualTo(30);
        assertThat(stock.amount(COBBLE)).isEqualTo(4);
    }

    @Test
    void an_item_is_not_spent_twice_for_an_item_key_and_a_tag_key() {
        var stock = new Stockpile();
        stock.deposit(ResourceId.parse("oak_log"), 5);

        boolean paid = Payment.tryPay(stock, Map.of(new Item(ResourceId.parse("oak_log")), 3L, LOGS, 3L), GROUPS);

        assertThat(paid).isFalse();
        assertThat(stock.amount(ResourceId.parse("oak_log"))).isEqualTo(5);
    }

    @Test
    void parses_item_and_tag_keys() {
        assertThat(MaterialKey.parse("#minecraft:logs")).isEqualTo(new Tag(ResourceId.parse("logs")));
        assertThat(MaterialKey.parse("cobblestone")).isEqualTo(COBBLESTONE);
        assertThat(MaterialKey.parse("#minecraft:logs").toString()).isEqualTo("#minecraft:logs");
    }
}
