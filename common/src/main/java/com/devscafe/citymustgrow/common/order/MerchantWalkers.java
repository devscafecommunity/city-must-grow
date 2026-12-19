package com.devscafe.citymustgrow.common.order;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.core.order.MaterialOrder;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The merchant's caravan, seen (decision village-progression §19): on the last day of an order's
 * journey, while its village is loaded, a caravaneer (an actor) leading a llama with chests comes in
 * from the edge of the loaded land, along one of the village's roads when it has one, and walks to the
 * village. The order stays the only record of the goods, so nothing is duplicated:
 * <ul>
 *   <li>reaching the village delivers the order then and there (ahead of its day);</li>
 *   <li>the caravaneer killed, the land unloaded under it, or stuck for {@link #GIVE_UP_TICKS}: the
 *       figures leave and the order arrives on its day all the same (a merchant sends another cart; a
 *       killed one brings the player nothing);</li>
 * </ul>
 * Figures are never saved with the world; a llama left behind by a crash is cleared on sight.
 */
public final class MerchantWalkers {

    static final String TAG = "citymustgrow.merchant";
    static final ResourceId CARAVANEER = ResourceId.parse("citymustgrow:caravaneer");
    /** How far from the village the merchant appears, at most (the nearest loaded spot inwards). */
    public static final int SPAWN_DISTANCE = 48;
    /** Nearer than this the merchant is in the village: the order is delivered. */
    static final int ARRIVED = 10;
    /** The walker heads this far ahead of where it stands, towards the village. */
    private static final int STRIDE = 10;
    private static final double WALK_SPEED = 0.7;
    private static final long ORDER_HOLD_TICKS = 40;
    /** A merchant that has not arrived after this long is taken as arrived (it was stuck on the way). */
    static final long GIVE_UP_TICKS = 3 * 60 * 20;

    private record Walker(UUID actor, UUID llama, Position destination, long since) {
    }

    private final ServerLevel level;
    private final VillageRepository villages;
    private final Personas personas;
    private final Function<VillageId, List<Position>> roads;
    private final int spawnDistance;
    private final Map<MaterialOrder, Walker> walkers = new HashMap<>();
    /** Orders already walked (and gone off the road early): they arrive on their day. */
    private final Set<MaterialOrder> walked = new HashSet<>();

    /**
     * @param roads         the columns of the roads that leave each village (empty: it has none)
     * @param spawnDistance how far out the merchant appears, at most
     */
    public MerchantWalkers(ServerLevel level, VillageRepository villages, Personas personas,
                           Function<VillageId, List<Position>> roads, int spawnDistance) {
        this.level = level;
        this.villages = villages;
        this.personas = personas;
        this.roads = roads;
        this.spawnDistance = spawnDistance;
    }

    /** Scheduler job (every second): {@code arrive} delivers an order whose caravan reached its village. */
    void step(List<MaterialOrder> open, long today, Predicate<MaterialOrder> arrive) {
        var onRoad = Set.copyOf(open);
        walked.retainAll(onRoad);
        for (var entry : List.copyOf(walkers.entrySet())) {
            follow(entry.getKey(), entry.getValue(), onRoad, arrive);
        }
        open.stream()
                .filter(order -> order.arrivalDay() - today <= 1)
                .filter(order -> !walkers.containsKey(order) && !walked.contains(order))
                .forEach(this::spawn);
        clearStrayLlamas();
    }

    /** Caravaneers on the road now. */
    public int walking() {
        return walkers.size();
    }

    private void follow(MaterialOrder order, Walker walker, Set<MaterialOrder> onRoad, Predicate<MaterialOrder> arrive) {
        var actor = level.getEntity(walker.actor()) instanceof Actor alive && alive.isAlive() ? alive : null;
        if (!onRoad.contains(order)) {
            leave(order, walker); // it arrived on its day while walking
            return;
        }
        if (actor == null || !level.isPositionEntityTicking(actor.blockPosition())) {
            leave(order, walker);
            walked.add(order);
            return;
        }
        boolean there = horizontal(actor.blockPosition(), walker.destination()) <= (long) ARRIVED * ARRIVED;
        if (there || level.getGameTime() - walker.since() >= GIVE_UP_TICKS) {
            arrive.test(order);
            leave(order, walker);
            return;
        }
        var target = stepTowards(actor.blockPosition(), walker.destination());
        actor.followOrdersUntil(level.getGameTime() + ORDER_HOLD_TICKS);
        actor.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, WALK_SPEED);
    }

    private void spawn(MaterialOrder order) {
        var village = villages.find(order.village());
        var persona = personas.get(CARAVANEER);
        if (village.isEmpty() || persona.isEmpty() || !ticking(village.get().site().center())) {
            return;
        }
        var start = start(village.get(), order);
        if (start.isEmpty()) {
            return;
        }
        var at = start.get();
        var actor = Actor.spawn(level, persona.get(), at);
        actor.makeEphemeral();
        actor.serve(village.get().id(), village.get().name(), persona.get());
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
        walkers.put(order, new Walker(actor.getUUID(), llamaId, village.get().site().center(), level.getGameTime()));
        CityMustGrow.LOG.info("A merchant's caravan comes to {} from {}: {}", village.get().name(), at.toShortString(),
                LevelOrders.describe(order));
    }

    /**
     * Where the merchant appears: on a road of the village, the loaded column farthest out within
     * {@link #spawnDistance}; without one, the farthest loaded dry spot within it on a bearing drawn
     * from the order. Empty if nothing out there is loaded.
     */
    private Optional<BlockPos> start(Village village, MaterialOrder order) {
        var center = village.site().center();
        long most = (long) spawnDistance * spawnDistance;
        long least = (long) (ARRIVED + 2) * (ARRIVED + 2);
        var onRoad = roads.apply(village.id()).stream()
                .filter(column -> horizontal(column, center) <= most && horizontal(column, center) > least)
                .sorted(Comparator.comparingLong((Position column) -> -horizontal(column, center)))
                .map(column -> surface(column.x(), column.z()))
                .filter(this::standable)
                .findFirst();
        if (onRoad.isPresent()) {
            return onRoad;
        }
        double bearing = Math.floorMod(order.hashCode(), 360) * Math.PI / 180;
        return IntStream.iterate(spawnDistance, distance -> distance > ARRIVED + 2, distance -> distance - 4)
                .mapToObj(distance -> surface(center.x() + (int) Math.round(Math.cos(bearing) * distance),
                        center.z() + (int) Math.round(Math.sin(bearing) * distance)))
                .filter(this::standable)
                .findFirst();
    }

    private BlockPos surface(int x, int z) {
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
    }

    private boolean standable(BlockPos pos) {
        return level.isPositionEntityTicking(pos) && level.getFluidState(pos.below()).isEmpty()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /** A point {@link #STRIDE} blocks from {@code from} towards the destination, on the ground. */
    private BlockPos stepTowards(BlockPos from, Position destination) {
        double dx = destination.x() - from.getX();
        double dz = destination.z() - from.getZ();
        double length = Math.max(1, Math.sqrt(dx * dx + dz * dz));
        double stride = Math.min(STRIDE, length);
        return surface(from.getX() + (int) Math.round(dx / length * stride), from.getZ() + (int) Math.round(dz / length * stride));
    }

    /** The figures leave the road (into the village, or out of sight). */
    private void leave(MaterialOrder order, Walker walker) {
        walkers.remove(order);
        Optional.ofNullable(level.getEntity(walker.actor())).ifPresent(Entity::discard);
        if (walker.llama() != null) {
            Optional.ofNullable(level.getEntity(walker.llama())).ifPresent(Entity::discard);
        }
    }

    /** Llamas of merchants no longer walking (e.g. after a crash) are not left wandering around. */
    private void clearStrayLlamas() {
        var tracked = new HashSet<UUID>();
        walkers.values().forEach(walker -> tracked.add(walker.llama()));
        level.getEntities(EntityType.LLAMA, (Llama llama) -> llama.getTags().contains(TAG) && !tracked.contains(llama.getUUID()))
                .forEach(Entity::discard);
    }

    private boolean ticking(Position center) {
        return level.isPositionEntityTicking(new BlockPos(center.x(), center.y(), center.z()));
    }

    private static long horizontal(BlockPos pos, Position center) {
        long dx = pos.getX() - center.x();
        long dz = pos.getZ() - center.z();
        return dx * dx + dz * dz;
    }

    private static long horizontal(Position column, Position center) {
        long dx = column.x() - center.x();
        long dz = column.z() - center.z();
        return dx * dx + dz * dz;
    }
}
