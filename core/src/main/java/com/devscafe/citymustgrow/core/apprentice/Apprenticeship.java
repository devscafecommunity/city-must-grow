package com.devscafe.citymustgrow.core.apprentice;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The apprenticeship a player is in: the craft, the master and the master's village (as the world
 * names them), the chapter being done and how far each of its goals has got.
 *
 * @param without  whether the chapter is done by its {@link Chapter#otherwise} goals
 * @param choices  how the chapters that had a choice were settled, by chapter id
 * @param remarked the remarks the master already made, as {@code <chapter>/<remark>}
 */
public record Apprenticeship(String craft, String master, String village, int chapter, Map<String, Integer> progress,
                             long since, long chapterSince, boolean without, Map<String, String> choices,
                             List<String> remarked) {

    public Apprenticeship {
        Objects.requireNonNull(craft, "craft");
        Objects.requireNonNull(master, "master");
        Objects.requireNonNull(village, "village");
        progress = Collections.unmodifiableMap(new TreeMap<>(progress));
        choices = Collections.unmodifiableMap(new TreeMap<>(choices));
        remarked = List.copyOf(new TreeSet<>(remarked));
        chapter = Math.max(0, chapter);
    }

    public int progress(String goal) {
        return progress.getOrDefault(goal, 0);
    }

    Apprenticeship with(Map<String, Integer> made, List<String> said) {
        return new Apprenticeship(craft, master, village, chapter, made, since, chapterSince, without, choices, said);
    }

    Apprenticeship at(int next, long day, Map<String, String> settled) {
        return new Apprenticeship(craft, master, village, next, Map.of(), since, day, false, settled, remarked);
    }

    Apprenticeship under(String newMaster, String newVillage) {
        return new Apprenticeship(craft, newMaster, newVillage, chapter, progress, since, chapterSince, without, choices, remarked);
    }

    Apprenticeship doneWithout() {
        return new Apprenticeship(craft, master, village, chapter, Map.of(), since, chapterSince, true, choices, remarked);
    }
}
