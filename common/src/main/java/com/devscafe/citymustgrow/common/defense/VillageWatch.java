package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.Actor;
import com.devscafe.citymustgrow.core.defense.Situation;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.Creeper;

/**
 * What one village's defense sees this step: its villagers, its guards (hired actors and iron golems), the hostiles
 * around it, whether a raid is on or its bell is ringing, and its watchtowers (its
 * {@link #watchtowers()} lots, which see far and need no relay), the posts on its archer
 * towers and on the walk of its wall ({@link #posts()}, RP.1; {@link #wall()} has the way up to
 * those of the wall), its houses ({@link #shelters()}), the villagers inside one
 * of them right now ({@link #indoors()}) and the bunks of its garrisons ({@link #bunks()}), where
 * its guards rest.
 */
record VillageWatch(Village village, BlockPos center, List<com.devscafe.citymustgrow.common.actor.Actor> civilians, List<PathfinderMob> guards,
                    List<Mob> hostiles, boolean raid, boolean bellRinging, List<Position> watchtowers,
                    List<Position> shelters, boolean night, Position rally, List<Position> perimeter,
                    List<Position> inner, Optional<PathfinderMob> spotter, List<Position> posts,
                    Map<UUID, Position> indoors, WallWalk wall, List<Position> bunks) {

    /** A village with no watchtower lots nor shelters, by day. */
    VillageWatch(Village village, BlockPos center, List<com.devscafe.citymustgrow.common.actor.Actor> civilians, List<PathfinderMob> guards,
                List<Mob> hostiles, boolean raid, boolean bellRinging) {
        this(village, center, civilians, guards, hostiles, raid, bellRinging, List.of(), List.of(), false,
                SettlementScanner.position(center), List.of(), List.of(), Optional.empty(), List.of(), Map.of(),
                WallWalk.NONE, List.of());
    }

    /** The same watch with other guards (lent to or borrowed from neighbours). */
    VillageWatch withGuards(List<PathfinderMob> otherGuards) {
        return new VillageWatch(village, center, civilians, otherGuards, hostiles, raid, bellRinging, watchtowers,
                shelters, night, rally, perimeter, inner, spotter, posts, indoors, wall, bunks);
    }

    static final ResourceId WATCHTOWER = ResourceId.parse("citymustgrow:watchtower");
    /** Guards of this persona take the posts on the archer towers (RP.1). */
    static final ResourceId ARCHER = ResourceId.parse("citymustgrow:archer");

    /** Creepers are never a melee target for guards, even though they are watched and reported. */
    Situation situation(long now) {
        var meleeUnsafe = hostiles.stream().filter(Creeper.class::isInstance).map(Entity::getUUID)
                .collect(Collectors.toSet());
        // The spotter sees far like a watchtower: a hostile near it warns the whole village at once.
        var lookouts = new ArrayList<>(watchtowers);
        spotter.ifPresent(lookout -> lookouts.add(SettlementScanner.position(lookout.blockPosition())));
        return new Situation(rally, actors(civilians), actors(guards), actors(hostiles),
                meleeUnsafe, lookouts, shelters, raid, night, now, perimeter, inner, posts, archers(), indoors, bunks);
    }

    /** The guards that are archers (hired actors of the archer persona), whoever lent them. */
    private Set<UUID> archers() {
        return guards.stream()
                .filter(guard -> guard instanceof com.devscafe.citymustgrow.common.actor.Actor actor
                        && actor.persona().filter(ARCHER::equals).isPresent())
                .map(Entity::getUUID)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    Map<UUID, com.devscafe.citymustgrow.common.actor.Actor> civiliansById() {
        return byId(civilians);
    }

    Map<UUID, PathfinderMob> guardsById() {
        return byId(guards);
    }

    private static List<Actor> actors(List<? extends Entity> entities) {
        return entities.stream()
                .map(entity -> new Actor(entity.getUUID(), SettlementScanner.position(entity.blockPosition())))
                .toList();
    }

    private static <E extends Entity> Map<UUID, E> byId(List<E> entities) {
        return entities.stream().collect(Collectors.toMap(Entity::getUUID, Function.identity(), (a, b) -> a));
    }

    /** Entities nearest the center first (ties by id), at most {@code limit}: the scan budget. */
    static <E extends Entity> List<E> nearestFirst(List<E> entities, BlockPos center, int limit) {
        return entities.stream()
                .sorted(Comparator.comparingDouble((E entity) -> entity.blockPosition().distSqr(center))
                        .thenComparing(Entity::getUUID))
                .limit(limit)
                .toList();
    }
}
