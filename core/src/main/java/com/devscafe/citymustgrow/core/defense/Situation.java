package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the world looks like around one village this step, as read by the adapter.
 *
 * @param rally       where the guards gather and hold (the village center, its bell, or the square at
 *                    its hall's door); villagers hide there only in a village with no house at all
 * @param civilians   the village's villagers
 * @param guards      the village's guards
 * @param hostiles    every hostile in the watched area, seen by someone or not
 * @param meleeUnsafe ids (among {@code hostiles}) guards must never be ordered to intercept
 *                    (creepers: villagers still flee them, but a golem walking up makes them
 *                    explode)
 * @param watchtowers positions that see far and need no relay: a hostile near one warns the
 *                    whole village at once
 * @param shelters    the houses villagers hide in (built ones, and those the world gave the village:
 *                    wherever it has beds under a roof): several refuges in a big village
 * @param raid        whether a raid is going on at the village
 * @param night       whether it is night: calm guards then split between rounds and rest
 * @param now         game time
 * @param perimeter   the round around the outer buildings, on dry ground ({@link Routes#perimeter});
 *                    empty: a plain ring around the rally point
 * @param inner       the round around the village's heart, along its ways out; empty: a plain ring
 * @param posts       where archers stand: the top of each archer tower, and the posts on the walk
 *                    of a wall of whole blocks ({@link WallPosts})
 * @param archers     the guards (among {@code guards}) that shoot
 * @param indoors     the villagers inside a house right now (under its roof, no hostile in there with
 *                    them) and the shelter, one of {@code shelters}, they are in
 * @param bunks       the bunks of the village's garrisons, where its guards sleep off a night they do not
 *                    walk; empty: they rest in the shelter nearest the rally point
 */
public record Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                        Set<UUID> meleeUnsafe, List<Position> watchtowers, List<Position> shelters, boolean raid,
                        boolean night, long now, List<Position> perimeter, List<Position> inner,
                        List<Position> posts, Set<UUID> archers, Map<UUID, Position> indoors, List<Position> bunks) {

    public Situation {
        bunks = List.copyOf(bunks);
        indoors = Map.copyOf(indoors);
        posts = List.copyOf(posts);
        archers = Set.copyOf(archers);
        civilians = List.copyOf(civilians);
        guards = List.copyOf(guards);
        hostiles = List.copyOf(hostiles);
        meleeUnsafe = Set.copyOf(meleeUnsafe);
        watchtowers = List.copyOf(watchtowers);
        shelters = List.copyOf(shelters);
        perimeter = List.copyOf(perimeter);
        inner = List.copyOf(inner);
    }

    /** The same situation with other posts (those nobody found a way to left out). */
    public Situation withPosts(List<Position> others) {
        return new Situation(rally, civilians, guards, hostiles, meleeUnsafe, watchtowers, shelters, raid, night, now,
                perimeter, inner, others, archers, indoors, bunks);
    }

    /** The same situation with the bunks of a garrison to rest in. */
    public Situation withBunks(List<Position> others) {
        return new Situation(rally, civilians, guards, hostiles, meleeUnsafe, watchtowers, shelters, raid, night, now,
                perimeter, inner, posts, archers, indoors, others);
    }

    /** No garrison: the guards rest in a shelter. */
    public Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                     Set<UUID> meleeUnsafe, List<Position> watchtowers, List<Position> shelters, boolean raid,
                     boolean night, long now, List<Position> perimeter, List<Position> inner,
                     List<Position> posts, Set<UUID> archers, Map<UUID, Position> indoors) {
        this(rally, civilians, guards, hostiles, meleeUnsafe, watchtowers, shelters, raid, night, now, perimeter, inner,
                posts, archers, indoors, List.of());
    }

    /** Nobody indoors. */
    public Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                     Set<UUID> meleeUnsafe, List<Position> watchtowers, List<Position> shelters, boolean raid,
                     boolean night, long now, List<Position> perimeter, List<Position> inner,
                     List<Position> posts, Set<UUID> archers) {
        this(rally, civilians, guards, hostiles, meleeUnsafe, watchtowers, shelters, raid, night, now, perimeter, inner,
                posts, archers, Map.of());
    }

    /** No archer posts (RP.1). */
    public Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                     Set<UUID> meleeUnsafe, List<Position> watchtowers, List<Position> shelters, boolean raid,
                     boolean night, long now, List<Position> perimeter, List<Position> inner) {
        this(rally, civilians, guards, hostiles, meleeUnsafe, watchtowers, shelters, raid, night, now, perimeter, inner,
                List.of(), Set.of());
    }

    /** Rounds on plain rings around the rally point. */
    public Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                     Set<UUID> meleeUnsafe, List<Position> watchtowers, List<Position> shelters, boolean raid,
                     boolean night, long now) {
        this(rally, civilians, guards, hostiles, meleeUnsafe, watchtowers, shelters, raid, night, now, List.of(),
                List.of());
    }

    /** No shelters, by day. */
    public Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                     Set<UUID> meleeUnsafe, List<Position> watchtowers, boolean raid, long now) {
        this(rally, civilians, guards, hostiles, meleeUnsafe, watchtowers, List.of(), raid, false, now);
    }

    /** No watchtowers. */
    public Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                     Set<UUID> meleeUnsafe, boolean raid, long now) {
        this(rally, civilians, guards, hostiles, meleeUnsafe, List.of(), List.of(), raid, false, now);
    }

    /** No hostile among {@code hostiles} is unsafe to melee, no watchtowers. */
    public Situation(Position rally, List<Actor> civilians, List<Actor> guards, List<Actor> hostiles, boolean raid,
                     long now) {
        this(rally, civilians, guards, hostiles, Set.of(), List.of(), List.of(), raid, false, now);
    }
}
