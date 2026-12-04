package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.VillageDeliveries;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.work.WoodcutterTask;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.phys.AABB;

/**
 * Turns the abstract workforce into villagers doing real work, for villages whose center is
 * being ticked (near a player). Unemployed adult villagers around the center are picked as
 * woodcutters, closest to the center first (UUID breaks ties), as many as the workforce says. Everything a task brings home goes
 * through {@link VillageDeliveries}, so the daily abstract production only tops up the rest.
 *
 * <p>Tasks are transient: when a village unloads or a worker is no longer needed, its task is
 * stopped and whatever it carries is handed in.
 */
public final class PhysicalWork {

    public static final ResourceId WOODCUTTER = ResourceId.of("citymustgrow", "woodcutter");
    /** Villagers this far from the center belong to the village. */
    public static final int VILLAGE_RADIUS = 48;

    private final ServerLevel level;
    private final VillageRepository villages;
    private final LevelForest forest;
    private final Map<UUID, WoodcutterTask> tasks = new HashMap<>();

    public PhysicalWork(ServerLevel level, VillageRepository villages) {
        this.level = level;
        this.villages = villages;
        this.forest = new LevelForest(level);
    }

    /** Scheduler job: refresh worker assignments and advance every task one step. */
    public void step() {
        Set<UUID> assigned = new HashSet<>();
        villages.all().stream()
                .filter(this::isActive)
                .forEach(village -> assign(village, assigned));
        stopTasksNotIn(assigned);
        tasks.values().forEach(WoodcutterTask::step);
    }

    public int activeWorkers() {
        return tasks.size();
    }

    private boolean isActive(Village village) {
        var center = village.site().center();
        return level.isPositionEntityTicking(new BlockPos(center.x(), center.y(), center.z()));
    }

    private void assign(Village village, Set<UUID> assigned) {
        int wanted = village.workforce().workers(WOODCUTTER);
        unemployedAround(village).stream()
                .filter(villager -> !assigned.contains(villager.getUUID()))
                .limit(wanted)
                .forEach(villager -> {
                    assigned.add(villager.getUUID());
                    tasks.computeIfAbsent(villager.getUUID(), id -> newTask(village, villager));
                });
    }

    private WoodcutterTask newTask(Village village, Villager villager) {
        return new WoodcutterTask(forest, new VillagerBody(villager), village.site().center(),
                VillageDeliveries.forJob(village, WOODCUTTER, villages), WoodcutterTask.Settings.defaults());
    }

    private List<Villager> unemployedAround(Village village) {
        var center = village.site().center();
        var box = new AABB(new BlockPos(center.x(), center.y(), center.z())).inflate(VILLAGE_RADIUS);
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        return level.getEntitiesOfClass(Villager.class, box, PhysicalWork::isUnemployedAdult).stream()
                .sorted(Comparator.comparingDouble((Villager villager) -> villager.blockPosition().distSqr(centerPos))
                        .thenComparing(Villager::getUUID))
                .toList();
    }

    private static boolean isUnemployedAdult(Villager villager) {
        return villager.isAlive() && !villager.isBaby()
                && villager.getVillagerData().profession().is(VillagerProfession.NONE);
    }

    private void stopTasksNotIn(Set<UUID> assigned) {
        var gone = tasks.keySet().stream().filter(id -> !assigned.contains(id)).collect(Collectors.toSet());
        gone.forEach(id -> tasks.remove(id).stop());
    }
}
