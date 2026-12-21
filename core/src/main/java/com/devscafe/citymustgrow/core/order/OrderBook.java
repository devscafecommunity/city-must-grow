package com.devscafe.citymustgrow.core.order;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * Aggregate of a dimension's material orders: the orders on the road, in the order they were
 * placed, and each village's {@link Account}. Mutated on the server thread only; {@link #snapshot()}
 * shares it.
 */
public final class OrderBook {

    /** Everything the book knows, for saving. */
    public record State(List<MaterialOrder> orders, NavigableMap<VillageId, Account> accounts) {

        public State {
            orders = List.copyOf(orders);
            accounts = Collections.unmodifiableNavigableMap(new TreeMap<>(accounts));
        }
    }

    private final List<MaterialOrder> orders = new ArrayList<>();
    private final TreeMap<VillageId, Account> accounts = new TreeMap<>();

    public static OrderBook restore(State state) {
        var book = new OrderBook();
        book.orders.addAll(state.orders());
        book.accounts.putAll(state.accounts());
        return book;
    }

    public State snapshot() {
        return new State(orders, accounts);
    }

    /** Orders on the road, in the order they were placed. */
    public List<MaterialOrder> orders() {
        return Collections.unmodifiableList(orders);
    }

    /** The orders on their way to {@code village}. */
    public List<MaterialOrder> of(VillageId village) {
        return orders.stream().filter(order -> order.village().equals(village)).toList();
    }

    public Account account(VillageId village) {
        return Optional.ofNullable(accounts.get(village)).orElse(Account.NEW);
    }

    void keep(VillageId village, Account account) {
        accounts.put(village, account);
    }

    void place(MaterialOrder order) {
        orders.add(order);
    }

    /** Goods already on their way to {@code village}. */
    public Map<ResourceId, Long> incoming(VillageId village) {
        var goods = new TreeMap<ResourceId, Long>();
        of(village).forEach(order -> order.goods().forEach((good, units) -> goods.merge(good, units, Long::sum)));
        return goods;
    }

    /** Removes and returns the orders accepted by {@code due}, in the order they were placed. */
    List<MaterialOrder> arrivals(Predicate<MaterialOrder> due) {
        var arrived = orders.stream().filter(due).toList();
        orders.removeAll(arrived);
        return arrived;
    }

    /** The village is gone: its account is closed and its orders are lost on the road. */
    public void forget(VillageId village) {
        accounts.remove(village);
        orders.removeIf(order -> order.village().equals(village));
    }
}
