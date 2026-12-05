package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * The village's warehouse in the world: a chest that shows (part of) the {@link Stockpile}.
 * The stockpile stays the single source of truth; the chest is a window onto it that players
 * can take from and give to. Each {@link #reconcile reconciliation} turns the difference between
 * what the chest showed and what it holds now into stock changes, then decides what to show next.
 */
public final class Storehouse {

    /** Persistent state: where the chest is and what was last put in it. */
    public record State(Position chest, NavigableMap<ResourceId, Long> shown) {

        public State {
            Objects.requireNonNull(chest, "chest");
            shown = Collections.unmodifiableNavigableMap(new TreeMap<>(shown));
        }
    }

    private final Position chest;
    private final TreeMap<ResourceId, Long> shown = new TreeMap<>();
    /** Players seen with the chest open since the last reconciliation (transient, never saved). */
    private final Set<UUID> users = new LinkedHashSet<>();

    public Storehouse(Position chest) {
        this.chest = Objects.requireNonNull(chest, "chest");
    }

    public static Storehouse restore(State state) {
        var storehouse = new Storehouse(state.chest());
        storehouse.shown.putAll(state.shown());
        return storehouse;
    }

    /**
     * The same storehouse with its chest moved, contents and all, to {@code to} (the village moved
     * its heart into the town hall): what it showed is still shown, so nothing is counted twice.
     */
    public Storehouse movedTo(Position to) {
        var moved = restore(new State(to, shown));
        moved.users.addAll(users);
        return moved;
    }

    public Position chest() {
        return chest;
    }

    public NavigableMap<ResourceId, Long> shown() {
        return Collections.unmodifiableNavigableMap(shown);
    }

    public State state() {
        return new State(chest, shown);
    }

    /** Remembers who has the chest open, to answer for what is missing once it closes. */
    public void openedBy(Set<UUID> players) {
        users.addAll(players);
    }

    /** Who had the chest open since the last reconciliation; forgets them. */
    public Set<UUID> takeUsers() {
        var seen = Set.copyOf(users);
        users.clear();
        return seen;
    }

    /** Plain goods the chest showed that are no longer in it, per item. */
    public Map<ResourceId, Long> missingFrom(Map<ResourceId, Long> inChest) {
        var missing = new TreeMap<ResourceId, Long>();
        shown.forEach((item, amount) -> {
            long gone = amount - inChest.getOrDefault(item, 0L);
            if (gone > 0) {
                missing.put(item, gone);
            }
        });
        return missing;
    }

    /**
     * Applies what players took from / put in the chest to the stock, then returns what the chest
     * must show now: the largest stocks first, as many as fit in {@code slots}. Resources with a
     * stack size of 0 are not items and are never shown.
     *
     * @param inChest the plain goods the chest holds now
     */
    public NavigableMap<ResourceId, Long> reconcile(Stockpile stock, Map<ResourceId, Long> inChest, int slots,
                                                    ToIntFunction<ResourceId> stackSize) {
        var touched = new LinkedHashSet<>(shown.keySet());
        touched.addAll(inChest.keySet());
        touched.forEach(item -> applyChange(stock, item, inChest.getOrDefault(item, 0L) - shown.getOrDefault(item, 0L)));
        shown.clear();
        shown.putAll(display(stock, slots, stackSize));
        return shown();
    }

    /** The chest is gone (broken, burnt): what it showed has left the village. */
    public void lose(Stockpile stock) {
        shown.forEach(stock::withdrawUpTo);
        shown.clear();
    }

    private static void applyChange(Stockpile stock, ResourceId item, long change) {
        if (change > 0) {
            stock.deposit(item, change);
        } else if (change < 0) {
            stock.withdrawUpTo(item, -change);
        }
    }

    private static Map<ResourceId, Long> display(Stockpile stock, int slots, ToIntFunction<ResourceId> stackSize) {
        var display = new TreeMap<ResourceId, Long>();
        var slotsLeft = new long[] {slots};
        stock.snapshot().entrySet().stream()
                .filter(entry -> entry.getValue() > 0 && stackSize.applyAsInt(entry.getKey()) > 0)
                .sorted(Comparator.comparing(Map.Entry<ResourceId, Long>::getValue).reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> {
                    long stack = stackSize.applyAsInt(entry.getKey());
                    long units = Math.min(entry.getValue(), slotsLeft[0] * stack);
                    if (units > 0) {
                        display.put(entry.getKey(), units);
                        slotsLeft[0] -= (units + stack - 1) / stack;
                    }
                });
        return display;
    }
}
