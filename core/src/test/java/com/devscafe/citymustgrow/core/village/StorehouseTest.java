package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Map;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class StorehouseTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId LOG = ResourceId.parse("oak_log");
    private static final ResourceId STONE = ResourceId.parse("cobblestone");
    private static final ResourceId UNKNOWN = ResourceId.parse("somepack:not_an_item");
    private static final ToIntFunction<ResourceId> STACKS = item -> item.equals(UNKNOWN) ? 0 : 64;

    private final Stockpile stock = new Stockpile();
    private final Storehouse storehouse = new Storehouse(new Position(1, 64, 0));

    @Test
    void shows_the_stock_in_the_chest() {
        stock.deposit(BREAD, 10);
        stock.deposit(LOG, 70);

        var display = storehouse.reconcile(stock, Map.of(), 27, STACKS);

        assertThat(display).containsExactlyInAnyOrderEntriesOf(Map.of(BREAD, 10L, LOG, 70L));
        assertThat(storehouse.shown()).isEqualTo(display);
    }

    @Test
    void items_taken_from_the_chest_leave_the_stock() {
        stock.deposit(BREAD, 10);
        storehouse.reconcile(stock, Map.of(), 27, STACKS);

        var display = storehouse.reconcile(stock, Map.of(BREAD, 6L), 27, STACKS);

        assertThat(stock.amount(BREAD)).isEqualTo(6);
        assertThat(display).containsEntry(BREAD, 6L);
    }

    @Test
    void items_put_in_the_chest_join_the_stock() {
        stock.deposit(BREAD, 10);
        storehouse.reconcile(stock, Map.of(), 27, STACKS);

        storehouse.reconcile(stock, Map.of(BREAD, 10L, STONE, 5L), 27, STACKS);

        assertThat(stock.amount(STONE)).isEqualTo(5);
        assertThat(stock.amount(BREAD)).isEqualTo(10);
    }

    @Test
    void stock_changed_by_the_village_meanwhile_is_kept() {
        stock.deposit(BREAD, 10);
        storehouse.reconcile(stock, Map.of(), 27, STACKS);
        stock.withdrawUpTo(BREAD, 4); // eaten
        stock.deposit(LOG, 3);         // delivered by a woodcutter

        var display = storehouse.reconcile(stock, Map.of(BREAD, 10L), 27, STACKS);

        assertThat(stock.amount(BREAD)).isEqualTo(6);
        assertThat(display).containsEntry(BREAD, 6L).containsEntry(LOG, 3L);
    }

    @Test
    void when_the_chest_is_too_small_the_largest_stocks_are_shown_first() {
        stock.deposit(STONE, 64 * 3);
        stock.deposit(LOG, 100);
        stock.deposit(BREAD, 5);

        var display = storehouse.reconcile(stock, Map.of(), 4, STACKS);

        assertThat(display).containsExactlyInAnyOrderEntriesOf(Map.of(STONE, 192L, LOG, 64L));
    }

    @Test
    void resources_that_are_not_items_are_never_shown_and_never_lost() {
        stock.deposit(UNKNOWN, 5);

        var display = storehouse.reconcile(stock, Map.of(), 27, STACKS);
        storehouse.reconcile(stock, Map.of(), 27, STACKS);

        assertThat(display).doesNotContainKey(UNKNOWN);
        assertThat(stock.amount(UNKNOWN)).isEqualTo(5);
    }

    @Test
    void losing_the_chest_loses_what_it_showed() {
        stock.deposit(BREAD, 10);
        stock.deposit(UNKNOWN, 2);
        storehouse.reconcile(stock, Map.of(), 27, STACKS);

        storehouse.lose(stock);

        assertThat(stock.amount(BREAD)).isZero();
        assertThat(stock.amount(UNKNOWN)).isEqualTo(2);
    }

    @Test
    void restored_storehouses_remember_what_they_showed() {
        stock.deposit(BREAD, 10);
        storehouse.reconcile(stock, Map.of(), 27, STACKS);

        var restored = Storehouse.restore(storehouse.state());
        restored.reconcile(stock, Map.of(BREAD, 3L), 27, STACKS);

        assertThat(stock.amount(BREAD)).isEqualTo(3);
    }

    @Test
    void a_moved_chest_keeps_what_it_showed_so_nothing_is_counted_twice() {
        stock.deposit(BREAD, 10);
        var display = storehouse.reconcile(stock, Map.of(), 27, STACKS);

        var moved = storehouse.movedTo(new Position(5, 65, 5));
        moved.reconcile(stock, display, 27, STACKS);

        assertThat(moved.chest()).isEqualTo(new Position(5, 65, 5));
        assertThat(stock.amount(BREAD)).isEqualTo(10);
        assertThat(moved.shown()).containsEntry(BREAD, 10L);
    }
}
