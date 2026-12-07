package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Reads the world around the villages whose center is being ticked (a player is near), with a
 * budget: only entities in a box around each center, nearest first, are looked at. Any of the
 * village's bells ringing (the player, or vanilla villagers seeing raiders) sounds its alarm.
 *
 * <p>Villagers belong to the nearest village center, so neighbouring villages never give orders to
 * the same entity; guards a village hired (actors) stay its own wherever they are. Iron golems are
 * never guards: they keep their vanilla life (only kept out of water), and actors nobody hired keep
 * to their own goals. Hostiles are shared: a zombie between two villages
 * threatens both. Creepers are reported and watched (civilians still flee them) but guards are
 * never sent to melee one, in {@link VillageWatch#situation}.
 */
final class DefenseScan {

    /** Hostiles this far from the center are watched. */
    static final int WATCH_RADIUS = 48;
    /** Villagers and golems this far from the center belong to the village. */
    static final int MEMBER_RADIUS = 32;
    private static final int VERTICAL_REACH = 16;
    private static final int MAX_CIVILIANS = 48;
    private static final int MAX_GUARDS = 8;
    private static final int MAX_HOSTILES = 24;
    private static final long ROUTES_TICKS = 1_200;
    /** A hired guard away this long (a day) is struck off the roster (R3.6). */
    static final long AWAY_TICKS = 24_000;
    /** The rally point stands this many blocks out of the hall's door (RP.1). */
    static final int RALLY_OUT = 2;
    /** Doors are looked for this many blocks above the hall's ground (a step or a raised floor). */
    private static final int DOOR_REACH = 2;
    static final ResourceId ARCHER_TOWER = ResourceId.parse("citymustgrow:archer_tower");

    private final ServerLevel level;
    private final DefenseSavedData rosters;
    private final Supplier<WorldContent> content;
    private final Map<VillageId, GuardRoutes> routes = new HashMap<>();
    private final Map<VillageId, Gathering> gatherings = new HashMap<>();
    /** Since when each hired guard that was not found has been away. */
    private final Map<UUID, Long> away = new HashMap<>();

    /** Where a village gathers, worked out for one hall and center (the door is looked up once). */
    private record Gathering(Optional<Lot> hall, Position center, Position rally) {
    }

    DefenseScan(ServerLevel level, DefenseSavedData rosters, Supplier<WorldContent> content) {
        this.level = level;
        this.rosters = rosters;
        this.content = content;
    }

    List<VillageWatch> watch(Collection<Village> villages) {
        var active = villages.stream().filter(this::isActive).sorted(Comparator.comparing(Village::id)).toList();
        return active.stream().map(village -> watchOne(village, active)).toList();
    }

    private VillageWatch watchOne(Village village, List<Village> active) {
        var center = blockPos(village.site().center());
        var members = new AABB(center).inflate(MEMBER_RADIUS, VERTICAL_REACH, MEMBER_RADIUS);
        var civilians = level.getEntitiesOfClass(Villager.class, members,
                villager -> villager.isAlive() && ownedBy(villager, village, active));
        // Iron golems are not the village's guards (second playtest): they keep their vanilla life,
        // only kept out of water. The village's guards are the actors it hired.
        level.getEntitiesOfClass(IronGolem.class, members, golem -> golem.isAlive() && !golem.isPlayerCreated())
                .forEach(Actor::keepOutOfWater);
        var hostiles = level.getEntitiesOfClass(Mob.class, new AABB(center).inflate(WATCH_RADIUS, VERTICAL_REACH, WATCH_RADIUS),
                ThreatFilter::counts);
        var guards = hired(village).stream().limit(MAX_GUARDS).toList();
        var raid = level.getRaidAt(center);
        var watchtowers = village.plan().lots().stream()
                .filter(lot -> lot.building().equals(VillageWatch.WATCHTOWER))
                .map(Lot::origin)
                .toList();
        var routes = routes(village);
        return new VillageWatch(village, center, VillageWatch.nearestFirst(civilians, center, MAX_CIVILIANS), guards,
                VillageWatch.nearestFirst(hostiles, center, MAX_HOSTILES), raid != null && raid.isActive(),
                bellRinging(center), watchtowers, shelters(village), level.isDarkOutside(), rally(village),
                routes.perimeter(), routes.inner(), spotter(village), posts(village));
    }

    /** The village's spotter, if it is around; one that is gone is struck off. */
    private Optional<PathfinderMob> spotter(Village village) {
        var spotter = rosters.spotter(village.id())
                .map(level::getEntity)
                .filter(Entity::isAlive)
                .filter(PathfinderMob.class::isInstance)
                .map(PathfinderMob.class::cast);
        if (spotter.isEmpty() && rosters.spotter(village.id()).isPresent()) {
            rosters.setSpotter(village.id(), Optional.empty());
        }
        return spotter;
    }

    /** The village's rounds, worked out again every minute (new houses, a moved bell). */
    private GuardRoutes routes(Village village) {
        long now = level.getGameTime();
        var known = routes.get(village.id());
        if (known != null && now - known.at() < ROUTES_TICKS && known.rally().equals(rally(village))) {
            return known;
        }
        var fresh = GuardRoutes.of(level, village, rally(village), now);
        routes.put(village.id(), fresh);
        return fresh;
    }

    /**
     * Where the village gathers: once the town hall is built, the square at its door,
     * {@link #RALLY_OUT} blocks out of it (RP.1). The hall itself is a shelter, for the night
     * and the alarm, not where the guards stand. Before the hall, the bell (the center).
     */
    Position rally(Village village) {
        var hall = TownHall.built(village);
        var center = village.site().center();
        var known = gatherings.get(village.id());
        if (known != null && known.hall().equals(hall) && known.center().equals(center)) {
            return known.rally();
        }
        var rally = hall.map(lot -> atTheDoor(village, lot)).orElse(center);
        gatherings.put(village.id(), new Gathering(hall, center, rally));
        return rally;
    }

    /**
     * Out of the hall's door that faces the rest of the village (the middle of the other lots;
     * south when there are none). With no door found, out of the middle of the side facing them.
     */
    private Position atTheDoor(Village village, Lot hall) {
        int midX = hall.origin().x() + hall.width() / 2;
        int midZ = hall.origin().z() + hall.depth() / 2;
        var others = village.plan().lots().stream().filter(lot -> !lot.equals(hall)).toList();
        double towardX = others.isEmpty() ? midX
                : others.stream().mapToDouble(lot -> lot.origin().x() + lot.width() / 2.0).average().orElse(midX);
        double towardZ = others.isEmpty() ? midZ + hall.depth()
                : others.stream().mapToDouble(lot -> lot.origin().z() + lot.depth() / 2.0).average().orElse(midZ);
        var door = doors(hall).stream()
                .min(Comparator.comparingDouble((BlockPos pos) -> square(pos.getX() - towardX) + square(pos.getZ() - towardZ))
                        .thenComparing(Comparator.naturalOrder()));
        int x;
        int z;
        if (door.isPresent()) {
            x = door.get().getX();
            z = door.get().getZ();
        } else if (Math.abs(towardX - midX) > Math.abs(towardZ - midZ)) {
            x = towardX < midX ? hall.origin().x() : hall.maxX();
            z = midZ;
        } else {
            x = midX;
            z = towardZ < midZ ? hall.origin().z() : hall.maxZ();
        }
        // Out through the side of the lot the spot is nearest to.
        int west = x - hall.origin().x();
        int east = hall.maxX() - x;
        int north = z - hall.origin().z();
        int south = hall.maxZ() - z;
        int nearest = Math.min(Math.min(west, east), Math.min(north, south));
        if (nearest == west) {
            x = hall.origin().x() - RALLY_OUT;
        } else if (nearest == east) {
            x = hall.maxX() + RALLY_OUT;
        } else if (nearest == north) {
            z = hall.origin().z() - RALLY_OUT;
        } else {
            z = hall.maxZ() + RALLY_OUT;
        }
        return new Position(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    /** The bottoms of the doors in the hall's lot, at its ground floor. */
    private List<BlockPos> doors(Lot hall) {
        var doors = new ArrayList<BlockPos>();
        for (int x = hall.origin().x(); x <= hall.maxX(); x++) {
            for (int z = hall.origin().z(); z <= hall.maxZ(); z++) {
                for (int y = hall.origin().y(); y <= hall.origin().y() + DOOR_REACH; y++) {
                    var pos = new BlockPos(x, y, z);
                    var state = level.getBlockState(pos);
                    if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                        doors.add(pos);
                    }
                }
            }
        }
        return doors;
    }

    private static double square(double value) {
        return value * value;
    }

    /**
     * The posts of the village: one on top of every built archer tower (RP.1), its highest floor
     * that is not a railing or a step, the one nearest the tower's middle.
     */
    private List<Position> posts(Village village) {
        var underway = village.underway();
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(ARCHER_TOWER))
                .filter(lot -> underway.map(building -> !building.equals(lot)).orElse(true))
                .flatMap(lot -> post(lot).stream())
                .toList();
    }

    private Optional<Position> post(Lot tower) {
        int midX = tower.origin().x() + tower.width() / 2;
        int midZ = tower.origin().z() + tower.depth() / 2;
        Position best = null;
        long bestDistance = Long.MAX_VALUE;
        for (int x = tower.origin().x(); x <= tower.maxX(); x++) {
            for (int z = tower.origin().z(); z <= tower.maxZ(); z++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                var floor = level.getBlockState(new BlockPos(x, y - 1, z)).getBlock();
                if (y <= tower.origin().y() + 2 || floor instanceof FenceBlock || floor instanceof WallBlock
                        || floor instanceof StairBlock) {
                    continue;
                }
                long distance = (long) (x - midX) * (x - midX) + (long) (z - midZ) * (z - midZ);
                if (best == null || y > best.y() || y == best.y() && distance < bestDistance) {
                    best = new Position(x, y, z);
                    bestDistance = distance;
                }
            }
        }
        return Optional.ofNullable(best);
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
        var building = village.underway();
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
     * The village's hired guards (actors, or golems hired before actors existed) that are around
     * (R3.6). One seen dying fell: struck off and replaced first ({@link DefenseSavedData#fallen}).
     * One not found is away (in a chunk that is not loaded, or wandered off): it stays the
     * village's for {@link #AWAY_TICKS}, so a restart or an unloaded chunk loses nobody, and only
     * then is struck off; if it turns up later it is taken back ({@link LevelDefense}).
     */
    private List<PathfinderMob> hired(Village village) {
        long now = level.getGameTime();
        var present = new ArrayList<PathfinderMob>();
        for (var id : rosters.hired(village.id())) {
            var entity = level.getEntity(id);
            if (entity instanceof PathfinderMob guard && guard.isAlive()) {
                away.remove(id);
                present.add(guard);
            } else if (entity instanceof LivingEntity dying && dying.isDeadOrDying()) {
                away.remove(id);
                rosters.fallen(village.id(), id);
            } else if (now - away.computeIfAbsent(id, missing -> now) >= AWAY_TICKS) {
                away.remove(id);
                rosters.dismiss(village.id(), id);
            }
        }
        return present;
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
