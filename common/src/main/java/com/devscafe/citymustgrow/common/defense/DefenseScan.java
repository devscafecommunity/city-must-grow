package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * Reads the world around the villages whose center is being ticked (a player is near), with a
 * budget: only entities in a box around each center, nearest first, are looked at. Any of the
 * village's bells ringing (the player, or vanilla villagers seeing raiders) sounds its alarm.
 *
 * <p>Villagers and iron golems belong to the nearest village center, so neighbouring villages
 * never give orders to the same entity; guards a village hired (actors) stay its own wherever they
 * are. Golems built by players are never drafted, nor are actors nobody hired (they keep to their
 * own goals). Hostiles are shared: a zombie between two villages
 * threatens both. Creepers are reported and watched (civilians still flee them) but guards are
 * never sent to melee one, in {@link VillageWatch#situation}.
 */
final class DefenseScan {

    /** The village's heart: once built, its rally point (Phase 3, after the first playtest). */
    static final ResourceId TOWN_HALL = ResourceId.parse("citymustgrow:town_hall");
    /** Hostiles this far from the center are watched. */
    static final int WATCH_RADIUS = 48;
    /** Villagers and golems this far from the center belong to the village. */
    static final int MEMBER_RADIUS = 32;
    private static final int VERTICAL_REACH = 16;
    private static final int MAX_CIVILIANS = 48;
    private static final int MAX_GUARDS = 8;
    private static final int MAX_HOSTILES = 24;

    private final ServerLevel level;
    private final DefenseSavedData rosters;
    private final Supplier<WorldContent> content;

    DefenseScan(ServerLevel level, DefenseSavedData rosters, Supplier<WorldContent> content) {
        this.level = level;
        this.rosters = rosters;
        this.content = content;
    }

    List<VillageWatch> watch(Collection<Village> villages) {
        var active = villages.stream().filter(this::isActive).sorted(Comparator.comparing(Village::id)).toList();
        Set<UUID> hiredAnywhere = active.stream()
                .flatMap(village -> rosters.hired(village.id()).stream())
                .collect(Collectors.toSet());
        return active.stream().map(village -> watchOne(village, active, hiredAnywhere)).toList();
    }

    private VillageWatch watchOne(Village village, List<Village> active, Set<UUID> hiredAnywhere) {
        var center = blockPos(village.site().center());
        var members = new AABB(center).inflate(MEMBER_RADIUS, VERTICAL_REACH, MEMBER_RADIUS);
        var civilians = level.getEntitiesOfClass(Villager.class, members,
                villager -> villager.isAlive() && ownedBy(villager, village, active));
        var natural = level.getEntitiesOfClass(IronGolem.class, members, golem -> golem.isAlive()
                && !golem.isPlayerCreated() && !hiredAnywhere.contains(golem.getUUID()) && ownedBy(golem, village, active));
        var hostiles = level.getEntitiesOfClass(Mob.class, new AABB(center).inflate(WATCH_RADIUS, VERTICAL_REACH, WATCH_RADIUS),
                DefenseScan::isThreat);
        var guards = Stream.concat(hired(village).stream(),
                        VillageWatch.nearestFirst(natural, center, MAX_GUARDS).stream().map(PathfinderMob.class::cast))
                .limit(MAX_GUARDS)
                .toList();
        var raid = level.getRaidAt(center);
        var watchtowers = village.plan().lots().stream()
                .filter(lot -> lot.building().equals(VillageWatch.WATCHTOWER))
                .map(Lot::origin)
                .toList();
        return new VillageWatch(village, center, VillageWatch.nearestFirst(civilians, center, MAX_CIVILIANS), guards,
                VillageWatch.nearestFirst(hostiles, center, MAX_HOSTILES), raid != null && raid.isActive(),
                bellRinging(center), watchtowers, shelters(village), level.isDarkOutside(), rally(village));
    }

    /** The town hall once built (the village's heart, where everyone gathers), else the bell / center. */
    static Position rally(Village village) {
        var building = village.construction().map(Construction::lot);
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(TOWN_HALL))
                .filter(lot -> building.map(underway -> !underway.equals(lot)).orElse(true))
                .findFirst()
                .map(lot -> new Position(lot.origin().x() + lot.width() / 2, lot.origin().y() + 1,
                        lot.origin().z() + lot.depth() / 2))
                .orElse(village.site().center());
    }

    /**
     * Where villagers can hide: the middle of every built lot of a shelter type (houses, the
     * storehouse), one block above its ground. The lot still under construction does not count.
     */
    private List<Position> shelters(Village village) {
        var shelterTypes = content.get().buildings().stream()
                .filter(BuildingType::shelter)
                .map(BuildingType::id)
                .collect(Collectors.toSet());
        var building = village.construction().map(Construction::lot);
        return village.plan().lots().stream()
                .filter(lot -> shelterTypes.contains(lot.building()))
                .filter(lot -> building.map(underway -> !underway.equals(lot)).orElse(true))
                .map(lot -> new Position(lot.origin().x() + lot.width() / 2, lot.origin().y() + 1,
                        lot.origin().z() + lot.depth() / 2))
                .toList();
    }

    /** Whether any of the village's bells (vanilla meeting points) is ringing. */
    private boolean bellRinging(BlockPos center) {
        return level.getPoiManager()
                .findAll(type -> type.is(PoiTypes.MEETING), pos -> true, center, MEMBER_RADIUS, PoiManager.Occupancy.ANY)
                .anyMatch(pos -> level.getBlockEntity(pos) instanceof BellBlockEntity bell && bell.shaking);
    }

    /**
     * The village's hired guards (actors, or golems hired before actors existed) that are still
     * around; the ones that are gone are dismissed.
     */
    private List<PathfinderMob> hired(Village village) {
        var present = rosters.hired(village.id()).stream()
                .map(level::getEntity)
                .filter(Objects::nonNull)
                .filter(Entity::isAlive)
                .filter(PathfinderMob.class::isInstance)
                .map(PathfinderMob.class::cast)
                .toList();
        var presentIds = present.stream().map(Entity::getUUID).collect(Collectors.toSet());
        rosters.hired(village.id()).stream()
                .filter(id -> !presentIds.contains(id))
                .toList()
                .forEach(id -> rosters.dismiss(village.id(), id));
        return present;
    }

    private static boolean isThreat(Mob mob) {
        return mob.isAlive() && mob instanceof Enemy;
    }

    /** Whether {@code village} is the active village nearest to the entity (ties: lowest id). */
    private static boolean ownedBy(Entity entity, Village village, List<Village> active) {
        var here = entity.blockPosition();
        VillageId nearest = active.stream()
                .min(Comparator.comparingDouble((Village candidate) -> blockPos(candidate.site().center()).distSqr(here))
                        .thenComparing(Village::id))
                .orElseThrow().id();
        return nearest.equals(village.id());
    }

    private boolean isActive(Village village) {
        return level.isPositionEntityTicking(blockPos(village.site().center()));
    }

    static BlockPos blockPos(Position position) {
        return new BlockPos(position.x(), position.y(), position.z());
    }
}
