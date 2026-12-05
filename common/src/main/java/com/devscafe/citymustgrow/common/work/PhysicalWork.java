package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.core.app.VillageDeliveries;
import com.devscafe.citymustgrow.core.building.BuilderTask;
import com.devscafe.citymustgrow.core.economy.Recipe;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.work.CropHarvesting;
import com.devscafe.citymustgrow.core.work.GatheringTask;
import com.devscafe.citymustgrow.core.work.Quarrying;
import com.devscafe.citymustgrow.core.work.TreeFelling;
import com.devscafe.citymustgrow.core.work.WorkSource;
import com.devscafe.citymustgrow.core.work.WorkerAssignment;
import com.devscafe.citymustgrow.core.work.WorkerTask;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.phys.AABB;

/**
 * Turns villages' needs into villagers doing real work, for villages whose center is being ticked
 * (near a player). Unemployed adult villagers around the center are given the jobs of the trade
 * table, in its order, as many as each trade wants; workers keep their job while it is still
 * wanted ({@link WorkerAssignment}). Gathered goods go through {@link VillageDeliveries}, so the
 * daily abstract production only tops up the rest; builders work on the village's construction.
 *
 * <p>Tasks are transient: when a village unloads, a worker is no longer needed or goes off duty
 * (running from danger), its task is stopped and whatever it carries is handed in.
 */
public final class PhysicalWork {

    public static final ResourceId BUILDER = ResourceId.of("citymustgrow", "builder");
    public static final ResourceId FARMER = ResourceId.of(ResourceId.DEFAULT_NAMESPACE, "farmer");
    public static final ResourceId WOODCUTTER = ResourceId.of("citymustgrow", "woodcutter");
    public static final ResourceId MINER = ResourceId.of("citymustgrow", "miner");
    /** Debug ultra tick: every task takes this many steps per work step. */
    public static final int ULTRA_SPEED = 10;
    /** Villagers this far from the center belong to the village. */
    public static final int VILLAGE_RADIUS = 48;

    /** A job: how many workers a village wants for it and how one of them starts working. */
    private record Trade(ToIntFunction<Village> wanted, BiFunction<Village, Villager, Optional<WorkerTask>> start) {
    }

    private record Assignment(ResourceId job, WorkerTask task) {
    }

    private final ServerLevel level;
    private final VillageRepository villages;
    private final TemplateBlueprints blueprints;
    private final LevelConstruction construction;
    private final Consumer<Village> onBuilt;
    /** Villagers busy with something more urgent (running from danger) are not put to work. */
    private final Predicate<UUID> offDuty;
    /** Jobs in staffing priority order: building first, then food. */
    private final Map<ResourceId, Trade> trades = new LinkedHashMap<>();
    private final Map<UUID, Assignment> assignments = new HashMap<>();
    private final LevelBuilders builders;
    private int speed = 1;

    public PhysicalWork(ServerLevel level, VillageRepository villages, TemplateBlueprints blueprints,
                        Consumer<Village> onBuilt, Predicate<UUID> offDuty, Personas personas) {
        this.level = level;
        this.builders = new LevelBuilders(level, personas);
        this.villages = villages;
        this.blueprints = blueprints;
        this.construction = new LevelConstruction(level, blueprints);
        this.onBuilt = onBuilt;
        this.offDuty = offDuty;
        trades.put(BUILDER, new Trade(village -> village.construction().isPresent() ? 1 : 0, this::startBuilding));
        trades.put(FARMER, gathering(FARMER, new CropHarvesting(new LevelFields(level)), GatheringTask.Settings.forCrops(),
                List.of(Recipe.BREAD)));
        trades.put(WOODCUTTER, gathering(WOODCUTTER, new TreeFelling(new LevelForest(level)),
                GatheringTask.Settings.forTrees(), List.of()));
        trades.put(MINER, gathering(MINER, new Quarrying(new LevelRock(level)), GatheringTask.Settings.forRock(), List.of()));
    }

    /** Scheduler job: refresh worker assignments and advance every task one step. */
    public void step() {
        var staffed = new HashMap<UUID, Assignment>();
        villages.all().stream()
                .filter(this::isActive)
                .forEach(village -> {
                    staff(village, staffed);
                    sendBuilder(village, staffed);
                });
        assignments.entrySet().stream()
                .filter(entry -> staffed.get(entry.getKey()) != entry.getValue())
                .forEach(entry -> entry.getValue().task().stop());
        assignments.clear();
        assignments.putAll(staffed);
        for (int i = 0; i < speed; i++) {
            assignments.values().stream().filter(assignment -> !assignment.task().finished())
                    .forEach(assignment -> assignment.task().step());
        }
    }

    /** Task steps per work step: 1, or more under the debug ultra tick. */
    public void speed(int steps) {
        speed = Math.max(1, steps);
    }

    public int activeWorkers() {
        return assignments.size();
    }

    private Trade gathering(ResourceId job, WorkSource source, GatheringTask.Settings settings, List<Recipe> recipes) {
        return new Trade(village -> village.workforce().workers(job), (village, villager) -> Optional.of(
                new GatheringTask(source, new VillagerBody(villager), village.site().center(),
                        VillageDeliveries.forJob(village, job, villages, recipes), settings)));
    }

    private Optional<WorkerTask> startBuilding(Village village, Villager villager) {
        return village.construction().flatMap(site -> blueprints.find(site.blueprint())
                .map(loaded -> new BuilderTask(site, loaded.blueprint(), construction, new VillagerBody(villager),
                        () -> villages.save(village), () -> onBuilt.accept(village))));
    }

    /**
     * Every village that builds gets its own builder actor on the works too, besides any unemployed
     * villager: natural villages have next to none (second playtest: works stayed at 0%).
     */
    private void sendBuilder(Village village, Map<UUID, Assignment> staffed) {
        if (village.construction().isEmpty()) {
            return;
        }
        builders.builder(village).ifPresent(actor -> keepOrStartBuilding(village, actor)
                .ifPresent(assignment -> staffed.put(actor.getUUID(), assignment)));
    }

    private Optional<Assignment> keepOrStartBuilding(Village village, Actor actor) {
        var existing = assignments.get(actor.getUUID());
        if (existing != null && !existing.task().finished()) {
            return Optional.of(existing);
        }
        return village.construction().flatMap(site -> blueprints.find(site.blueprint())
                .map(loaded -> new Assignment(BUILDER, new BuilderTask(site, loaded.blueprint(), construction,
                        new ActorBody(actor), () -> villages.save(village), () -> onBuilt.accept(village)))));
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
        trades.forEach((job, trade) -> wanted.put(job, trade.wanted().applyAsInt(village)));
        var current = assignments.entrySet().stream()
                .filter(entry -> candidates.containsKey(entry.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().job()));

        WorkerAssignment.assign(wanted, current, List.copyOf(candidates.keySet()))
                .forEach((id, job) -> keepOrStart(village, candidates.get(id), job)
                        .ifPresent(assignment -> staffed.put(id, assignment)));
    }

    /** The worker's current task if it is still doing this job, otherwise a fresh one. */
    private Optional<Assignment> keepOrStart(Village village, Villager villager, ResourceId job) {
        var existing = assignments.get(villager.getUUID());
        if (existing != null && existing.job().equals(job) && !existing.task().finished()) {
            return Optional.of(existing);
        }
        return trades.get(job).start().apply(village, villager).map(task -> new Assignment(job, task));
    }

    private List<Villager> unemployedAround(Village village) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        var box = new AABB(centerPos).inflate(VILLAGE_RADIUS);
        return level.getEntitiesOfClass(Villager.class, box, villager -> isUnemployedAdult(villager)
                        && !offDuty.test(villager.getUUID())).stream()
                .sorted(Comparator.comparingDouble((Villager villager) -> villager.blockPosition().distSqr(centerPos))
                        .thenComparing(Villager::getUUID))
                .toList();
    }

    /**
     * Adults with no profession that are not on their way to one: a villager whose brain found a free
     * workstation (a lectern, a cartography table...) is left to vanilla, or work would keep it busy
     * forever and it would never take the job (first playtest: no librarians, no cartographers).
     */
    private static boolean isUnemployedAdult(Villager villager) {
        return villager.isAlive() && !villager.isBaby()
                && villager.getVillagerData().profession().is(VillagerProfession.NONE)
                && !villager.getBrain().hasMemoryValue(MemoryModuleType.POTENTIAL_JOB_SITE);
    }
}
