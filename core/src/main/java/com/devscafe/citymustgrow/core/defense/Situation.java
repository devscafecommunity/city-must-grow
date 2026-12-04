package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * What the world looks like around one village this step, as read by the adapter.
 *
 * @param rally       the safe place villagers gather at (the village center, its bell)
 * @param civilians   the village's villagers
 * @param guards      the village's guards
 * @param hostiles    every hostile in the watched area, seen by someone or not
 * @param meleeUnsafe ids (among {@code hostiles}) guards must never be ordered to intercept
 *                    (creepers: villagers still flee them, but a golem walking up makes them
 *                    explode)
 * @param watchtowers positions that see far and need no relay: a hostile near one warns the
 *                    whole village at once
 * @param raid        whether a raid is going on at the village
 * @param now         game time
 */
public record Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                        Set<UUID> meleeUnsafe, List<Position> watchtowers, boolean raid, long now) {

    public Situation {
        civilians = List.copyOf(civilians);
        guards = List.copyOf(guards);
        hostiles = List.copyOf(hostiles);
        meleeUnsafe = Set.copyOf(meleeUnsafe);
        watchtowers = List.copyOf(watchtowers);
    }

    /** No watchtowers. */
    public Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                     Set<UUID> meleeUnsafe, boolean raid, long now) {
        this(rally, civilians, guards, hostiles, meleeUnsafe, List.of(), raid, now);
    }

    /** No hostile among {@code hostiles} is unsafe to melee, no watchtowers. */
    public Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles, boolean raid,
                     long now) {
        this(rally, civilians, guards, hostiles, Set.of(), List.of(), raid, now);
    }
}
