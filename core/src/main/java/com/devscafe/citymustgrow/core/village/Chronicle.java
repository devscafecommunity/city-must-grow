package com.devscafe.citymustgrow.core.village;

import java.util.ArrayDeque;
import java.util.List;

/**
 * The village's log: the last few things that happened to it as a whole (rationing begins, people
 * leave hungry, the village is merged). Bounded, oldest first; each entry is a key a front end
 * translates, the day it happened and one number (how many people, how much stock).
 */
public final class Chronicle {

    public static final int CAPACITY = 30;

    /** Something that happened on {@code day}; {@code key} says what, {@code amount} how much. */
    public record Entry(long day, String key, long amount) {
    }

    private final ArrayDeque<Entry> entries = new ArrayDeque<>();

    public void record(long day, String key, long amount) {
        if (entries.size() == CAPACITY) {
            entries.removeFirst();
        }
        entries.addLast(new Entry(day, key, amount));
    }

    /** Oldest first. */
    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    void restore(List<Entry> saved) {
        entries.clear();
        saved.stream().skip(Math.max(0, saved.size() - CAPACITY)).forEach(entries::addLast);
    }
}
