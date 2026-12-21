package com.devscafe.citymustgrow.core.chronicle;

import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

/**
 * A village's recent days, one {@link DayLedger} each, the last {@link #DAYS_KEPT} kept (as many
 * pages as the book has room for). Days are written as they happen ({@link #note}); older ones are
 * forgotten.
 */
public final class DayLedgers {

    public static final int DAYS_KEPT = 40;

    private final TreeMap<Long, DayLedger> days = new TreeMap<>();

    /** The ledger of {@code day} with {@code fact} written in it. */
    public DayLedger note(long day, UnaryOperator<DayLedger> fact) {
        var written = fact.apply(days.getOrDefault(day, DayLedger.of(day)));
        days.put(day, written);
        while (days.size() > DAYS_KEPT) {
            days.pollFirstEntry();
        }
        return written;
    }

    public Optional<DayLedger> of(long day) {
        return Optional.ofNullable(days.get(day));
    }

    /** Oldest first. */
    public List<DayLedger> days() {
        return List.copyOf(days.values());
    }

    public void restore(List<DayLedger> saved) {
        days.clear();
        saved.forEach(ledger -> days.put(ledger.day(), ledger));
        while (days.size() > DAYS_KEPT) {
            days.pollFirstEntry();
        }
    }
}
