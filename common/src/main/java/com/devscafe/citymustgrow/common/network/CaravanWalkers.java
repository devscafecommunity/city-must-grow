package com.devscafe.citymustgrow.common.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.core.app.NetworkService;
import com.devscafe.citymustgrow.core.network.Caravan;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Physical caravans (Phase 5): while both villages of a caravan on the road are loaded and a road
 * joins them, a caravaneer (an actor) leads a llama along it. The caravan record stays the only
 * source of truth for the goods, so nothing is ever duplicated:
 * <ul>
 *   <li>reaching the destination delivers the caravan then and there (earlier than its day);</li>
 *   <li>the caravaneer killed on the road: the caravan is robbed (half the goods lost, the relation
 *       suffers, {@link NetworkService#rob});</li>
 *   <li>the road unloaded under it: the figures leave and the caravan travels on abstractly.</li>
 * </ul>
 * Figures are never saved with the world; a llama left behind by a crash is cleared on sight.
 */
final class CaravanWalkers {

    static final String TAG = "citymustgrow.caravan";
    static final ResourceId CARAVANEER = ResourceId.parse("citymustgrow:caravaneer");
    /** The walker heads this many road columns ahead of where it stands. */
    private static final int LOOK_AHEAD = 8;
    private static final double WALK_SPEED = 0.8;
    /** Orders hold this long; the job runs every second. */
    private static final long ORDER_HOLD_TICKS = 40;

    private record Walker(UUID actor, UUID llama, List<RoadPoint> path, Position destination) {
    }

    private final ServerLevel level;
    private final VillageRepository villages;
    private final Personas personas;
    private final Map<Caravan, Walker> walkers = new HashMap<>();
    /** Caravans already walked (and left the road unloaded): they travel on abstractly. */
    private final Set<Caravan> walked = new HashSet<>();

    CaravanWalkers(ServerLevel level, VillageRepository villages, Personas personas) {
        this.level = level;
        this.villages = villages;
        this.personas = personas;
    }

    /** Scheduler job (every second). */
    void step(VillageNetwork network, NetworkService service, int plazaClearance) {
        var onRoad = Set.copyOf(network.caravans());
        walked.retainAll(onRoad);
        for (var entry : List.copyOf(walkers.entrySet())) {
            follow(entry.getKey(), entry.getValue(), onRoad, service, plazaClearance);
        }
        for (var caravan : network.caravans()) {
            if (!walkers.containsKey(caravan) && !walked.contains(caravan)) {
                network.road(Link.between(caravan.from(), caravan.to()))
                        .ifPresent(road -> spawn(caravan, road.columns(), plazaClearance));
            }
        }
        clearStrayLlamas();
    }

    int walking() {
        return walkers.size();
    }

    private void follow(Caravan caravan, Walker walker, Set<Caravan> onRoad, NetworkService service, int plazaClearance) {
        var actor = level.getEntity(walker.actor()) instanceof Actor alive ? alive : null;
        if (!onRoad.contains(caravan)) {
            leave(caravan, walker); // delivered on its day while walking
            return;
        }
        if (actor == null || !actor.isAlive()) {
            if (actor != null || level.isLoaded(lastKnown(walker))) {
                var lost = service.rob(caravan);
                CityMustGrow.LOG.info("A caravan from {} to {} was attacked on the road: {} lost", caravan.from(),
                        caravan.to(), lost);
            }
            leave(caravan, walker);
            return;
        }
        if (!level.isPositionEntityTicking(actor.blockPosition())) {
            leave(caravan, walker);
            walked.add(caravan);
            return;
        }
        long reach = (long) (plazaClearance + 2) * (plazaClearance + 2);
        if (horizontalDistanceSquared(actor.blockPosition(), walker.destination()) <= reach) {
            service.deliverNow(caravan);
            leave(caravan, walker);
            return;
        }
        int here = nearest(walker.path(), actor.blockPosition());
        var next = walker.path().get(Math.min(walker.path().size() - 1, here + LOOK_AHEAD));
        var target = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(next.x(), 0, next.z()));
        actor.followOrdersUntil(level.getGameTime() + ORDER_HOLD_TICKS);
        actor.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, WALK_SPEED);
    }

    private void spawn(Caravan caravan, List<RoadPoint> columns, int plazaClearance) {
        var from = villages.find(caravan.from());
        var to = villages.find(caravan.to());
        if (from.isEmpty() || to.isEmpty() || !ticking(from.get()) || !ticking(to.get())) {
            return;
        }
        var persona = personas.get(CARAVANEER);
        if (persona.isEmpty() || columns.size() < 2) {
            return;
        }
        var path = new ArrayList<>(columns);
        var origin = from.get().site().center();
        if (squared(path.getLast(), origin) < squared(path.getFirst(), origin)) {
            Collections.reverse(path);
        }
        var start = path.stream()
                .filter(point -> squared(point, origin) > (long) (plazaClearance + 2) * (plazaClearance + 2))
                .findFirst();
        if (start.isEmpty()) {
            return;
        }
        var at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                new BlockPos(start.get().x(), 0, start.get().z()));
        if (!level.isPositionEntityTicking(at)) {
            return;
        }
        var actor = Actor.spawn(level, persona.get(), at);
        actor.makeEphemeral();
        actor.serve(from.get().id(), from.get().name(), persona.get());
        var llama = EntityType.LLAMA.create(level, EntitySpawnReason.MOB_SUMMONED);
        UUID llamaId = null;
        if (llama != null) {
            llama.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 1.5, 0, 0);
            llama.setChest(true);
            llama.addTag(TAG);
            level.addFreshEntity(llama);
            llama.setLeashedTo(actor, true);
            llamaId = llama.getUUID();
        }
        walkers.put(caravan, new Walker(actor.getUUID(), llamaId, List.copyOf(path), to.get().site().center()));
    }

    /** The figures leave the road (into a village, or out of sight). */
    private void leave(Caravan caravan, Walker walker) {
        walkers.remove(caravan);
        Optional.ofNullable(level.getEntity(walker.actor())).ifPresent(Entity::discard);
        if (walker.llama() != null) {
            Optional.ofNullable(level.getEntity(walker.llama())).ifPresent(Entity::discard);
        }
    }

    /** Llamas of caravans no longer walking (e.g. after a crash) are not left wandering around. */
    private void clearStrayLlamas() {
        var tracked = new HashSet<UUID>();
        walkers.values().forEach(walker -> tracked.add(walker.llama()));
        level.getEntities(EntityType.LLAMA, (Llama llama) -> llama.getTags().contains(TAG) && !tracked.contains(llama.getUUID()))
                .forEach(Entity::discard);
    }

    private BlockPos lastKnown(Walker walker) {
        var first = walker.path().getFirst();
        return new BlockPos(first.x(), 0, first.z());
    }

    private boolean ticking(Village village) {
        var center = village.site().center();
        return level.isPositionEntityTicking(new BlockPos(center.x(), center.y(), center.z()));
    }

    private static int nearest(List<RoadPoint> path, BlockPos pos) {
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < path.size(); i++) {
            long dx = path.get(i).x() - pos.getX();
            long dz = path.get(i).z() - pos.getZ();
            if (dx * dx + dz * dz < bestDistance) {
                bestDistance = dx * dx + dz * dz;
                best = i;
            }
        }
        return best;
    }

    private static long squared(RoadPoint point, Position center) {
        long dx = point.x() - center.x();
        long dz = point.z() - center.z();
        return dx * dx + dz * dz;
    }

    private static long horizontalDistanceSquared(BlockPos pos, Position center) {
        long dx = pos.getX() - center.x();
        long dz = pos.getZ() - center.z();
        return dx * dx + dz * dz;
    }
}
