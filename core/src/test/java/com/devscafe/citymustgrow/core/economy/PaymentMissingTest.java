package com.devscafe.citymustgrow.core.economy;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What a stock lacks to pay a cost, key by key, counted the way {@link Payment} pays. */
class PaymentMissingTest {

    private static final MaterialKey LOGS = MaterialKey.parse("#minecraft:logs");
    private static final MaterialKey COBBLE = MaterialKey.parse("minecraft:cobblestone");
    private static final MaterialKey COAL = MaterialKey.parse("minecraft:coal");
    private static final ItemGroups GROUPS = (group, item) -> group.path().equals("logs") && item.path().endsWith("_log");

    private final Stockpile stock = new Stockpile();

    @Test
    void a_stock_that_pays_lacks_nothing() {
        stock.deposit(ResourceId.parse("oak_log"), 30);
        stock.deposit(ResourceId.parse("cobblestone"), 10);

        assertThat(Payment.missing(stock, Map.of(LOGS, 20L, COBBLE, 10L), GROUPS)).isEmpty();
    }

    @Test
    void each_key_says_how_much_it_still_lacks() {
        stock.deposit(ResourceId.parse("spruce_log"), 30);
        stock.deposit(ResourceId.parse("cobblestone"), 24);

        assertThat(Payment.missing(stock, Map.of(LOGS, 20L, COBBLE, 100L, COAL, 3L), GROUPS))
                .containsExactlyEntriesOf(new java.util.TreeMap<>(Map.of(COAL, 3L, COBBLE, 76L)));
    }

    @Test
    void cut_stone_counts_for_cobblestone_as_it_does_when_paying() {
        stock.deposit(Payment.CUT_STONE, 10);
        stock.deposit(ResourceId.parse("cobblestone"), 5);

        assertThat(Payment.missing(stock, Map.of(COBBLE, 30L), GROUPS)).containsExactlyEntriesOf(Map.of(COBBLE, 5L));
        assertThat(Payment.canPay(stock, Map.of(COBBLE, 25L), GROUPS)).isTrue();
    }

    @Test
    void an_item_is_never_counted_for_two_keys() {
        stock.deposit(ResourceId.parse("oak_log"), 10);

        assertThat(Payment.missing(stock, Map.of(LOGS, 8L, MaterialKey.parse("minecraft:oak_log"), 8L), GROUPS))
                .containsExactlyEntriesOf(Map.of(LOGS, 6L));
    }
}
