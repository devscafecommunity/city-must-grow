package com.devscafe.citymustgrow.core.order;

import com.devscafe.citymustgrow.core.economy.MaterialKey;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;

/**
 * One village's dealings with merchants: what it is watching (each material its next building
 * lacks, since when and how much it lacked then), the week it is in and what it ordered in it, and
 * the last day it weighed an order. Immutable; the book swaps it whole.
 */
public record Account(NavigableMap<MaterialKey, Watch> watches, long weekStart, long weekUnits, long weekEmeralds,
                      long lastDay) {

    /** A day no village has seen. */
    public static final long NEVER = Long.MIN_VALUE;
    public static final Account NEW = new Account(new TreeMap<>(), NEVER, 0, 0, NEVER);

    /** A material lacked since {@code sinceDay}, by {@code missingThen} units then. */
    public record Watch(long sinceDay, long missingThen) {
    }

    public Account {
        Objects.requireNonNull(watches, "watches");
        watches = Collections.unmodifiableNavigableMap(new TreeMap<>(watches));
    }

    /** The account in the week of {@code day}: a week past its start opens a new one, with nothing ordered. */
    Account rolledTo(long day) {
        return weekStart != NEVER && day - weekStart < 7 && day >= weekStart ? this
                : new Account(watches, day, 0, 0, lastDay);
    }

    Account watching(NavigableMap<MaterialKey, Watch> now, long day) {
        return new Account(now, weekStart, weekUnits, weekEmeralds, day);
    }

    Account ordered(long units, long emeralds) {
        return new Account(watches, weekStart, weekUnits + units, weekEmeralds + emeralds, lastDay);
    }
}
