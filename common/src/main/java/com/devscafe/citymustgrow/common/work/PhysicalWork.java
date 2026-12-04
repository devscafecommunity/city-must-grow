package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.VillageDeliveries;
import com.devscafe.citymustgrow.core.economy.Recipe;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.work.CropHarvesting;
import com.devscafe.citymustgrow.core.work.GatheringTask;
import com.devscafe.citymustgrow.core.work.Quarrying;
import com.devscafe.citymustgrow.core.work.TreeFelling;
import com.devscafe.citymustgrow.core.work.WorkSource;
import com.devscafe.citymustgrow.core.work.WorkerAssignment;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.phys.AABB;

/**
 * Turns the abstract workforce into villagers doing real work, for villages whose center is
 * being ticked (near a player). Unemployed adult villagers around the center are given the jobs
 * of {@link #TRADES}, closest to the center first, as many as the workforce says; workers keep
 * their job while it is still wanted ({@link WorkerAssignment}). Everything a task brings home
 * goes through {@link VillageDeliveries}, so the daily abstract production only tops up the rest.
 *
 * <p>Tasks are transient: when a village unloads or a worker is no longer needed, its task is
 * stopped and whatever it carries is handed in.
 */
public final class PhysicalWork {

    public static final ResourceId FARMER = ResourceId.of(ResourceId.DEFAULT_NAMESPACE, "farmer");
    public static final ResourceId WOODCUTTER = ResourceId.of("citymustgrow", "woodcutter");
    public static final ResourceId MINER = ResourceId.of("citymustgrow", "miner");
    /** Villagers this far from the center belong to the village. */
    public static final int VILLAGE_RADIUS = 48;

    /** How each physical job is done: where it works, its tunables and how goods are processed. */
    private record Trade(WorkSource source, GatheringTask.Settings settings, List<Recipe> recipes) {
    }

    private record Assignment(ResourceId job, GatheringTask task) {
    }

    private final ServerLevel level;
    private final VillageRepository villages;
    /** Jobs in staffing priority order: food first. */
    private final Map<ResourceId, Trade> trades = new LinkedHashMap<>();
    private final Map<UUID, Assignment> assignments = new HashMap<>();

    public PhysicalWork(ServerLevel level, VillageRepository villages) {
        this.level = level;
        this.villages = villages;
        trades.put(FARMER, new Trade(new CropHarvesting(new LevelFields(level)), GatheringTask.Settings.forCrops(),
                List.of(Recipe.BREAD)));
        trades.put(WOODCUTTER, new Trade(new TreeFelling(new LevelForest(level)), GatheringTask.Settings.forTrees(),
                List.of()));
        trades.put(MINER, new Trade(new Quarrying(new LevelRock(level)), GatheringTask.Settings.forRock(), List.of()));
    }

    /** Scheduler job: refresh worker assignments and advance every task one step. */
    public void step() {
        var staffed = new HashMap<UUID, Assignment>();
        villages.all().stream()
                .filter(this::isActive)
                .forEach(village -> staff(village, staffed));
        assignments.entrySet().stream()
                .filter(entry -> staffed.get(entry.getKey()) != entry.getValue())
                .forEach(entry -> entry.getValue().task().stop());
        assignments.clear();
        assignments.putAll(staffed);
        assignments.values().forEach(assignment -> assignment.task().step());
    }

    public int activeWorkers() {
        return assignments.size();
    }

    private boolean isActive(Village village) {
        var center = village.site().center();
        return level.isPositionEntityTicking(new BlockPos(center.x(), center.y(), center.z()));
    }

    private void staff(Village village, Map<UUID, Assignment> staffed) {
        var candidates = unemployedAround(village).stream()
                .filter(villager -> !staffed.containsKey(villager.getUUID()))
                .collect(Collectors.toMap(Villager::getUUID, villager -> villager, (a, b) -> a, LinkedHashMap::new));
        var wanted = new LinkedHashMap<ResourceId, Integer>();
        trades.keySet().forEach(job -> wanted.put(job, village.workforce().workers(job)));
        var current = assignments.entrySet().stream()
                .filter(entry -> candidates.containsKey(entry.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().job()));

        WorkerAssignment.assign(wanted, current, List.copyOf(candidates.keySet()))
                .forEach((id, job) -> staffed.put(id, keepOrStart(village, candidates.get(id), job)));
    }

    private Assignment keepOrStart(Village village, Villager villager, ResourceId job) {
        var existing = assignments.get(villager.getUUID());
        if (existing != null && existing.job().equals(job)) {
            return existing;
        }
        var trade = trades.get(job);
        var task = new GatheringTask(trade.source(), new VillagerBody(villager), village.site().center(),
                VillageDeliveries.forJob(village, job, villages, trade.recipes()), trade.settings());
        return new Assignment(job, task);
    }

    private List<Villager> unemployedAround(Village village) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        var box = new AABB(centerPos).inflate(VILLAGE_RADIUS);
        return level.getEntitiesOfClass(Villager.class, box, PhysicalWork::isUnemployedAdult).stream()
                .sorted(Comparator.comparingDouble((Villager villager) -> villager.blockPosition().distSqr(centerPos))
                        .thenComparing(Villager::getUUID))
                .toList();
    }

    private static boolean isUnemployedAdult(Villager villager) {
        return villager.isAlive() && !villager.isBaby()
                && villager.getVillagerData().profession().is(VillagerProfession.NONE);
    }
}
