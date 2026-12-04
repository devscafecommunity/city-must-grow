package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;

/**
 * What the world looks like around one village this step, as read by the adapter.
 *
 * @param rally     the safe place villagers gather at (the village center, its bell)
 * @param civilians the village's villagers
 * @param guards    the village's guards
 * @param hostiles  every hostile in the watched area, seen by someone or not
 * @param raid      whether a raid is going on at the village
 * @param now       game time
 */
public record Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                        boolean raid, long now) {

    public Situation {
        civilians = List.copyOf(civilians);
        guards = List.copyOf(guards);
        hostiles = List.copyOf(hostiles);
    }
}
