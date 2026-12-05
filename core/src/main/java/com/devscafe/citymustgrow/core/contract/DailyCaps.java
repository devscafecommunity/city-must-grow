package com.devscafe.citymustgrow.core.contract;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Trades used per game day under some key (a contract, a player, a village): the daily ceilings of
 * R1.22. A new day starts every key at zero. Kept in memory: a restart gives the day's allowance
 * again, which is no way to make more than the contracts' own pace allows.
 */
public final class DailyCaps<K> {

    private record Use(long day, int trades) {
    }

    private final Map<K, Use> uses = new LinkedHashMap<>();

    /** Spends one trade of {@code key}'s allowance for {@code day}; false (and nothing spent) when it is used up. */
    public boolean tryUse(K key, long day, int cap) {
        var use = uses.get(key);
        int used = use == null || use.day() != day ? 0 : use.trades();
        if (used >= cap) {
            return false;
        }
        uses.put(key, new Use(day, used + 1));
        return true;
    }

    /** Hands back a trade that was reserved but not made. */
    public void refund(K key, long day) {
        var use = uses.get(key);
        if (use != null && use.day() == day && use.trades() > 0) {
            uses.put(key, new Use(day, use.trades() - 1));
        }
    }

    public int used(K key, long day) {
        var use = uses.get(key);
        return use == null || use.day() != day ? 0 : use.trades();
    }
}
