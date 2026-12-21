package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.common.census.Offices;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.defense.LevelLighting;
import com.devscafe.citymustgrow.core.app.VillageDeliveries;
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.building.BuilderTask;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.economy.Recipe;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.work.CropHarvesting;
import com.devscafe.citymustgrow.core.work.Seeds;
import com.devscafe.citymustgrow.core.work.FarmZone;
import com.devscafe.citymustgrow.core.work.ErrandTask;
import com.devscafe.citymustgrow.core.work.GatheringTask;
import com.devscafe.citymustgrow.core.work.GoverningTrades;
import com.devscafe.citymustgrow.core.work.JobQuota;
import com.devscafe.citymustgrow.core.work.LandFirst;
import com.devscafe.citymustgrow.core.work.Mining;
import com.devscafe.citymustgrow.core.work.Quarrying;
import com.devscafe.citymustgrow.core.work.TreeFelling;
import com.devscafe.citymustgrow.core.work.UnreachablePlaces;
import com.devscafe.citymustgrow.core.work.WorkSource;
import com.devscafe.citymustgrow.core.work.WorkerAssignment;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.work.WorkerBody;
import com.devscafe.citymustgrow.core.work.WorkerTask;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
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
    /** A villager lending the builder a hand ({@link JobQuota#extraBuilders}). */
    public static final ResourceId EXTRA_BUILDER = ResourceId.of("citymustgrow", "extra_builder");
    /** The tool each trade carries while it works (R3.32). */
    private static final Map<ResourceId, net.minecraft.world.item.Item> TOOLS = Map.of(
            WOODCUTTER, net.minecraft.world.item.Items.STONE_AXE,
            FARMER, net.minecraft.world.item.Items.WOODEN_HOE,
            MINER, net.minecraft.world.item.Items.STONE_PICKAXE);
    /**
     * The village's builder raising its bridges and wall, once it has its town hall (RP.8: the
     * cartographer plans them, our builder builds them; vanilla villagers no longer do).
     */
    public static final ResourceId WALLER = ResourceId.of("citymustgrow", "waller");
    /** The builder on an errand to light a lamp. */
    static final ResourceId LAMPLIGHTER = ResourceId.of("citymustgrow", "lamplighter");
    /** Debug ultra tick: every task takes this many steps per work step. */
    public static final int ULTRA_SPEED = 10;
    /** Villagers this far from the center belong to the village. */
    public static final int VILLAGE_RADIUS = 48;
    /**
     * The office (actor persona) of each trade with tools (decision {@code villagers-oficios-e-governacao}
     * §3): an inhabitant given one of these jobs takes up the office and works as an actor of it.
     */
    public static final Map<ResourceId, ResourceId> WORK_OFFICES = Map.of(
            FARMER, ResourceId.parse("citymustgrow:farmer"),
            WOODCUTTER, ResourceId.parse("citymustgrow:woodcutter"),
            MINER, ResourceId.parse("citymustgrow:miner"));
    /** Off work, a gatherer strolls this close to the center. */
    private static final int WORKER_HOME_RADIUS = 32;
    /** The village's beds are looked up again this often (ten seconds). */
    private static final long BEDS_TICKS = 200;
    /** Home, a gatherer stays put this long, renewed by every step: it does not stroll off between two. */
    private static final long HOME_ORDERS_TICKS = 40;
    /** A gatherer this close to its bed is home. */
    private static final double HOME_REACH = 2.5;

    /** The beds of a village as of {@code at}. */
    private record Beds(long at, List<BlockPos> all) {
    }

    /** A job: how many workers a village wants for it and how one of them starts working. */
    private record Trade(ToIntFunction<Village> wanted, BiFunction<Village, WorkerBody, Optional<WorkerTask>> start) {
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
    /** The work each builder of a crew is on (decision oficinas-vivas §3). */
    private final Map<UUID, Construction> sites = new HashMap<>();
    private final LevelBuilders builders;
    private final LevelLighting lighting;
    private final LevelCartography cartography;
    private final WorkSource forest;
    private final WorkSource quarry;
    /** Each village's own mine (it remembers how far it has dug). */
    private final Map<VillageId, Mining> mines = new HashMap<>();
    /** Places a village's workers of a job could not reach, shared among them (R1.9). */
    private final Map<String, UnreachablePlaces> unreachable = new HashMap<>();
    /** Workers leave a place they could not reach alone this long (five minutes). */
    static final long UNREACHABLE_TICKS = 6_000;
    /** Since when each unemployed villager has had nothing to do. */
    private final Map<UUID, Long> idleSince = new HashMap<>();
    /** Since when each gatherer actor has had no job: after {@link JobQuota#IDLE_TICKS} it leaves its office. */
    private final Map<UUID, Long> joblessSince = new HashMap<>();
    private final Map<VillageId, Beds> beds = new HashMap<>();
    /** Whether a village's people are taking shelter (alarm, threats, a raid): its gatherers go home; never, till someone says. */
    private Predicate<Village> sheltering = village -> false;
    private final Personas personas;
    private int speed = 1;
    /** The jobs that build: their workers can be supervised. */
    private static final java.util.Set<ResourceId> BUILDS = java.util.Set.of(BUILDER, EXTRA_BUILDER);
    /** Each supervised builder's carried share of an extra step. */
    private final Map<UUID, com.devscafe.citymustgrow.core.progression.Pace> paces = new HashMap<>();

    public PhysicalWork(ServerLevel level, VillageRepository villages, TemplateBlueprints blueprints,
                        Consumer<Village> onBuilt, Predicate<UUID> offDuty, Personas personas) {
        this(level, villages, blueprints, onBuilt, offDuty, personas, Optional.empty());
    }

    /**
     * As above; with {@code costs} (the prices of the content loaded), the cartographer also raises
     * the towers and gatehouses of the village's wall ({@link LevelCartography#withPieces}).
     */
    public PhysicalWork(ServerLevel level, VillageRepository villages, TemplateBlueprints blueprints,
                        Consumer<Village> onBuilt, Predicate<UUID> offDuty, Personas personas,
                        Optional<java.util.function.Supplier<com.devscafe.citymustgrow.core.economy.MaterialCosts>> costs) {
        this.level = level;
        this.personas = personas;
        this.builders = new LevelBuilders(level, personas, villages::save);
        this.lighting = new LevelLighting(level);
        this.cartography = new LevelCartography(level, villages::save);
        costs.ifPresent(prices -> cartography.withPieces(blueprints, prices));
        this.villages = villages;
        this.blueprints = blueprints;
        this.construction = new LevelConstruction(level, blueprints);
        this.onBuilt = onBuilt;
        this.offDuty = offDuty;
        this.forest = new TreeFelling(new LevelForest(level));
        this.quarry = new Quarrying(new LevelRock(level));
        trades.put(BUILDER, new Trade(village -> village.construction().isPresent() ? 1 : 0, this::startBuilding));
        trades.put(FARMER, gathering(FARMER, village -> new CropHarvesting(new LevelFields(level, crop -> FarmZone.contains(village, crop)),
                        java.util.Optional.of(Seeds.vanilla(village.stockpile()))),
                GatheringTask.Settings.forCrops(), List.of(Recipe.BREAD, Recipe.PAPER)));
        trades.put(WOODCUTTER, gathering(WOODCUTTER, village -> forest, GatheringTask.Settings.forTrees(), List.of()));
        trades.put(MINER, gathering(MINER, this::rockFor, GatheringTask.Settings.forRock(), List.of()));
        trades.put(EXTRA_BUILDER, new Trade(village -> JobQuota.extraBuilders(village.construction().isPresent()),
                this::startBuilding));
    }

    /** Whether there is a work (bridge, wall) the village can pay for now; our builder works at any hour. */
    private boolean canBuildWorks(Village village) {
        return cartography.hasWork(village);
    }

    /** The cartographer lays the wall and the bridges only while a need of the village asks ({@link LevelCartography#orderedBy}). */
    public PhysicalWork orderedBy(java.util.function.BiPredicate<Village, com.devscafe.citymustgrow.core.rules.VillageWork> ordered) {
        cartography.orderedBy(ordered);
        return this;
    }

    /** Columns of bridge deck the village's footpaths still need ({@link LevelCartography#bridgesMissing}). */
    public int bridgesMissing(Village village) {
        return cartography.bridgesMissing(village);
    }

    /** Blocks of main street the village still has to pave ({@link LevelCartography#streetsMissing}). */
    public int streetsMissing(Village village) {
        return cartography.streetsMissing(village);
    }

    /** The building of {@code removable} in the way of the village's main street ({@link LevelCartography#inTheStreetsWay}). */
    public Optional<Lot> inTheStreetsWay(Village village, List<Lot> removable) {
        return cartography.inTheStreetsWay(village, removable);
    }

    /** The main street is trodden across the ground a building just left ({@link LevelCartography#openStreetOver}). */
    public int openStreetOver(Village village, Lot freed) {
        return cartography.openStreetOver(village, freed);
    }

    /** Whether the village's wall is closed ({@link LevelCartography#wallClosed}). */
    public boolean wallClosed(Village village) {
        return cartography.wallClosed(village);
    }

    /** What the village's wall is to be and how far along it is ({@link LevelCartography#wallReport}). */
    public String wallReport(Village village) {
        return cartography.wallReport(village);
    }

    /** Debug: the village's whole wall raised at once ({@link LevelCartography#raiseNow}). */
    public LevelCartography.Raised raiseWallNow(Village village, java.util.OptionalInt asLevel) {
        return cartography.raiseNow(village, asLevel);
    }

    /** Debug: the village's wall taken down at once ({@link LevelCartography#razeNow}). */
    public int razeWallNow(Village village) {
        return cartography.razeNow(village);
    }

    /** The towers and gatehouses of the village's wall ({@link LevelCartography#piecesOf}). */
    public List<com.devscafe.citymustgrow.core.app.WallPiece> wallPieces(Village village) {
        return cartography.piecesOf(village);
    }

    /** The battlements hung on the outer side of the village's wall ({@link LevelCartography#battlementsOf}). */
    public List<com.devscafe.citymustgrow.core.defense.WallPlan.Battlement> wallBattlements(Village village) {
        return cartography.battlementsOf(village);
    }

    /** The walk on the village's wall, for its defense ({@link LevelCartography#walkOf}). */
    public com.devscafe.citymustgrow.common.defense.WallWalk wallWalk(Village village) {
        return cartography.walkOf(village);
    }

    /** How many guards a village has to watch its wall's gateways ({@link LevelCartography#guardedBy}). */
    public PhysicalWork guardedBy(java.util.function.Function<Village, Integer> guardsFor) {
        cartography.guardedBy(guardsFor);
        return this;
    }

    /** The gaps of the village's wall ({@link LevelCartography#gatesOf}). */
    public List<Position> gatesOf(Village village) {
        return cartography.gatesOf(village);
    }

    /** A walk to the next bridge deck or wall column, laying it there. */
    private Optional<WorkerTask> errandFor(Village village, WorkerBody body, BlockPos near) {
        return cartography.next(village, near).map(spot -> new ErrandTask(body, spot, () -> {
            if (cartography.build(village, spot)) {
                villages.save(village);
            }
        }, () -> cartography.giveUp(village, spot)));
    }

    /**
     * Where the village's miners work: exposed rock faces first (cliffs and hillsides, never a pit);
     * a village with its town hall also opens a staircase mine ({@link Mining}) once there is none.
     */
    private WorkSource rockFor(Village village) {
        if (!VillageLevel.hasTownHall(village)) {
            return quarry;
        }
        var mine = mines.computeIfAbsent(village.id(), id -> new Mining(new LevelUnderground(level, () -> village.plan().lots()),
                village.site().center(), VILLAGE_RADIUS));
        return (around, radius) -> Stream.concat(quarry.worksitesNear(around, radius), mine.worksitesNear(around, radius));
    }

    /** The village's gatherers stop working and go home while {@code sheltering} says its people take shelter. */
    public PhysicalWork shelteringWhen(Predicate<Village> sheltering) {
        this.sheltering = sheltering;
        return this;
    }

    /** Scheduler job: refresh worker assignments and advance every task one step. */
    public void step() {
        var staffed = new HashMap<UUID, Assignment>();
        var seen = new HashSet<UUID>();
        villages.all().stream()
                .filter(this::isActive)
                .forEach(village -> {
                    var jobs = staff(village, staffed, seen);
                    sendBuilder(village, staffed, jobs);
                });
        idleSince.keySet().retainAll(seen);
        joblessSince.keySet().retainAll(seen);
        showTools(staffed);
        assignments.entrySet().stream()
                .filter(entry -> staffed.get(entry.getKey()) != entry.getValue())
                .forEach(entry -> entry.getValue().task().stop());
        assignments.clear();
        assignments.putAll(staffed);
        sites.keySet().retainAll(staffed.keySet());
        for (int i = 0; i < speed; i++) {
            assignments.values().stream().filter(assignment -> !assignment.task().finished())
                    .forEach(assignment -> assignment.task().step());
        }
        supervise();
    }

    /**
     * Builders with a player close by are supervised (decision ficha-do-jogador §4): the player
     * learns engineering, and the best supervisor's work-speed bonus adds up into extra steps.
     */
    private void supervise() {
        paces.keySet().retainAll(assignments.keySet());
        assignments.forEach((id, assignment) -> {
            if (!BUILDS.contains(assignment.job()) || assignment.task().finished() || level.getEntity(id) == null) {
                return;
            }
            int bonus = com.devscafe.citymustgrow.common.sheet.Sheets.supervise(level, level.getEntity(id).position());
            int extra = paces.computeIfAbsent(id, worker -> new com.devscafe.citymustgrow.core.progression.Pace()).extra(bonus);
            for (int i = 0; i < extra && !assignment.task().finished(); i++) {
                assignment.task().step();
            }
        });
    }

    /**
     * Workers carry their trade's tool in hand while they work, and put it away when they stop
     * (R3.32): only a plain tool of ours is ever taken back, never an item the villager held itself.
     * Never dropped, so a worker is no source of free tools.
     */
    private void showTools(Map<UUID, Assignment> staffed) {
        assignments.keySet().stream()
                .filter(id -> !staffed.containsKey(id))
                .map(level::getEntity)
                .filter(Townsfolk::is)
                .map(Actor.class::cast)
                .forEach(PhysicalWork::putToolAway);
        staffed.forEach((id, assignment) -> {
            var tool = TOOLS.get(assignment.job());
            if (tool != null && level.getEntity(id) instanceof Actor villager && villager.townsfolk() && villager.getMainHandItem().isEmpty()) {
                villager.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(tool));
                villager.setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND, 0);
            }
        });
    }

    private static void putToolAway(Actor villager) {
        var held = villager.getMainHandItem();
        if (TOOLS.containsValue(held.getItem()) && held.getComponentsPatch().isEmpty()) {
            villager.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.item.ItemStack.EMPTY);
        }
    }

    /** Task steps per work step: 1, or more under the debug ultra tick. */
    public void speed(int steps) {
        speed = Math.max(1, steps);
    }

    public int activeWorkers() {
        return assignments.size();
    }

    private Trade gathering(ResourceId job, Function<Village, WorkSource> source, GatheringTask.Settings settings,
                            List<Recipe> recipes) {
        return new Trade(village -> village.workforce().workers(job), (village, body) -> {
            // An iron tool of the forge's, if the village has one (decision oficinas-vivas §2).
            IronTools.take(village, job, body, () -> villages.save(village));
            return Optional.of(new GatheringTask(source.apply(village), body, village.site().center(),
                    IronTools.sharpened(job, body, VillageDeliveries.forJob(village, job, villages, recipes)), settings,
                    unreachable(village, job)));
        });
    }

    private UnreachablePlaces unreachable(Village village, ResourceId job) {
        return unreachable.computeIfAbsent(village.id().value() + "/" + job,
                key -> new UnreachablePlaces(level::getGameTime, UNREACHABLE_TICKS));
    }

    private Optional<WorkerTask> startBuilding(Village village, WorkerBody body) {
        return village.construction().flatMap(site -> blueprints.find(site.blueprint())
                .map(loaded -> builderTask(village, site, loaded, body)));
    }

    /**
     * A builder on the village's work. An improvement ({@link Construction#replaces}) follows its own
     * steps ({@link BuildOrder#upgrade}) and may take the old building's blocks out of the way.
     */
    private BuilderTask builderTask(Village village, Construction site, TemplateBlueprints.Loaded loaded, WorkerBody body) {
        // The work may have ended without this builder (abandoned, or finished by a debug command):
        // only the work still under way is ended.
        return new BuilderTask(site, loaded.blueprint(), stepsOf(site, loaded, blueprints), worldOf(site, construction), body,
                () -> villages.save(village), () -> {
                    if (village.constructions().contains(site)) {
                        // Of the works under way, this one is finished: it is the village's work while it is.
                        village.focus(site);
                        try {
                            onBuilt.accept(village);
                        } finally {
                            village.unfocus();
                        }
                    }
                });
    }

    /**
     * Debug: the village's work is done at once. Every step left is placed as a builder would
     * place it, and the work ends as a builder ends it (the building is looked over, a demolition
     * frees its lot). How many steps were done; empty if there is no work, or its blueprint
     * cannot be read.
     */
    public java.util.OptionalInt finishNow(Village village) {
        var work = village.construction();
        var loaded = work.flatMap(site -> blueprints.find(site.blueprint()));
        if (loaded.isEmpty()) {
            return java.util.OptionalInt.empty();
        }
        var site = work.get();
        var steps = stepsOf(site, loaded.get(), blueprints);
        var world = worldOf(site, construction);
        int done = 0;
        while (site.stepsDone() < steps.size()) {
            var step = steps.get(site.stepsDone());
            world.place(com.devscafe.citymustgrow.core.building.Orientation.place(site.lot(), loaded.get().blueprint(),
                    site.rotation(), step), loaded.get().blueprint(), step, site.rotation());
            site.advance();
            done++;
        }
        onBuilt.accept(village);
        return java.util.OptionalInt.of(done);
    }

    /**
     * The steps of a work: a building's ({@link BuildOrder#steps}), an improvement's with every
     * building it takes down ({@link BuildOrder#upgrade}), or a demolition's.
     */
    public static List<com.devscafe.citymustgrow.core.building.Placement> stepsOf(Construction site, TemplateBlueprints.Loaded loaded,
                                                                                 TemplateBlueprints blueprints) {
        if (site.demolition()) {
            return BuildOrder.demolition(loaded.blueprint());
        }
        var olds = site.takesDown().stream()
                .flatMap(old -> blueprints.find(old.blueprint()).stream()
                        .map(found -> new BuildOrder.Standing(found.blueprint(), old.lot(), old.rotation())))
                .toList();
        return olds.isEmpty() ? BuildOrder.steps(loaded.blueprint())
                : BuildOrder.upgrade(loaded.blueprint(), site.lot(), site.rotation(), olds);
    }

    /** The world a work is done in: the builder may take out of its way the buildings the work takes down, and no others. */
    public static LevelConstruction worldOf(Construction site, LevelConstruction construction) {
        if (site.demolition()) {
            return construction.replacing(new Construction.Replaced(site.lot(), site.blueprint(), site.rotation()));
        }
        return site.takesDown().isEmpty() ? construction : construction.replacing(site.takesDown());
    }

    /**
     * Every village that builds gets its own builder actor on the works too, besides any unemployed
     * villager: natural villages have next to none (second playtest: works stayed at 0%). Between
     * works the builder lights the posts the spotter marked, if the village can pay for the lamps,
     * then raises the bridges and the wall the cartographer planned (RP.8); with nothing else to do, it cuts wood if the village has no woodcutter, or stone if it has no
     * miner (always replanting), so the village's stock grows while a player is around.
     */
    private void sendBuilder(Village village, Map<UUID, Assignment> staffed, Map<UUID, ResourceId> jobs) {
        var works = village.constructions();
        if (!works.isEmpty()) {
            // A builder for every work under way (decision oficinas-vivas §3), each kept on the work it began.
            var named = level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.building.BuildersTablesSavedData.TYPE)
                    .of(village.id());
            var crew = builders.crew(village, works.size(), named, this::atWork, staffed::containsKey);
            var unstaffed = new java.util.ArrayList<>(works);
            var idle = new java.util.ArrayList<Actor>();
            for (var actor : crew) {
                var existing = assignments.get(actor.getUUID());
                var site = sites.get(actor.getUUID());
                if (existing != null && existing.job().equals(BUILDER) && !existing.task().finished() && site != null
                        && unstaffed.remove(site)) {
                    staffed.put(actor.getUUID(), existing);
                } else {
                    idle.add(actor);
                }
            }
            for (var actor : idle) {
                if (unstaffed.isEmpty()) {
                    break;
                }
                var site = unstaffed.removeFirst();
                blueprints.find(site.blueprint()).ifPresent(loaded -> {
                    sites.put(actor.getUUID(), site);
                    staffed.put(actor.getUUID(), new Assignment(BUILDER, builderTask(village, site, loaded, new ActorBody(actor))));
                });
            }
            return;
        }
        if (hasLampsToLight(village)) {
            builders.builder(village, this::atWork, staffed::containsKey).ifPresent(actor -> keepOrLight(village, actor)
                    .ifPresent(assignment -> staffed.put(actor.getUUID(), assignment)));
            return;
        }
        if (canBuildWorks(village)) {
            builders.builder(village, this::atWork, staffed::containsKey).ifPresent(actor -> keepOrRaise(village, actor)
                    .ifPresent(assignment -> staffed.put(actor.getUUID(), assignment)));
            return;
        }
        var idleJob = !jobs.containsValue(WOODCUTTER) ? Optional.of(WOODCUTTER)
                : !jobs.containsValue(MINER) ? Optional.of(MINER) : Optional.<ResourceId>empty();
        idleJob.flatMap(job -> builders.existing(village).map(actor -> keepOrGather(village, actor, job)))
                .ifPresent(assignment -> staffed.put(assignment.getKey(), assignment.getValue()));
    }

    /** Whether the worker is in the middle of a task (walking to it, or at it). */
    private boolean atWork(UUID worker) {
        var assignment = assignments.get(worker);
        return assignment != null && !assignment.task().finished();
    }

    /** The builder's gathering, kept while it is the same job (it carries its load between steps). */
    private Map.Entry<UUID, Assignment> keepOrGather(Village village, Actor actor, ResourceId job) {
        var existing = assignments.get(actor.getUUID());
        if (existing != null && existing.job().equals(job) && !existing.task().finished()) {
            return Map.entry(actor.getUUID(), existing);
        }
        var source = job.equals(WOODCUTTER) ? forest : quarry;
        var settings = job.equals(WOODCUTTER) ? GatheringTask.Settings.forTrees() : GatheringTask.Settings.forRock();
        return Map.entry(actor.getUUID(), new Assignment(job, new GatheringTask(source, new ActorBody(actor),
                village.site().center(), VillageDeliveries.forJob(village, job, villages, List.of()), settings,
                unreachable(village, job))));
    }

    /** The builder's current errand on the works, else a walk to the next bridge deck or wall column. */
    private Optional<Assignment> keepOrRaise(Village village, Actor actor) {
        var existing = assignments.get(actor.getUUID());
        if (existing != null && existing.job().equals(WALLER) && !existing.task().finished()) {
            return Optional.of(existing);
        }
        return errandFor(village, new ActorBody(actor), actor.blockPosition()).map(task -> new Assignment(WALLER, task));
    }

    private boolean hasLampsToLight(Village village) {
        return !lighting.marks(village).isEmpty() && lighting.affordable(village).isPresent();
    }

    /** The builder's current errand, else a walk to the nearest post to light it. */
    private Optional<Assignment> keepOrLight(Village village, Actor actor) {
        var existing = assignments.get(actor.getUUID());
        if (existing != null && existing.job().equals(LAMPLIGHTER) && !existing.task().finished()) {
            return Optional.of(existing);
        }
        var at = actor.blockPosition();
        return lighting.marks(village).stream()
                .min(Comparator.comparingDouble((Position mark) -> at.distSqr(new BlockPos(mark.x(), mark.y(), mark.z())))
                        .thenComparing(Comparator.naturalOrder()))
                .map(mark -> new Assignment(LAMPLIGHTER, new ErrandTask(new ActorBody(actor), mark, () -> {
                    if (lighting.light(village, mark)) {
                        villages.save(village);
                    }
                })));
    }

    private boolean isActive(Village village) {
        var center = village.site().center();
        return level.isPositionEntityTicking(new BlockPos(center.x(), center.y(), center.z()));
    }

    /**
     * Gives the village's unemployed their jobs: first the trades the village has always had
     * (builder, farmers, and woodcutters and miners as its workforce plans), then, among those idle
     * for a day ({@link JobQuota#IDLE_TICKS}), more of each land trade (farmers, woodcutters, then
     * miners), up to the level's quota, then a builder's helper. Returns who does what in this
     * village. Only in working hours: at night vanilla villagers rest (RP.9); the bookkeeping of
     * who is idle goes on.
     *
     * <p>Trades with tools are offices (decision §3): an inhabitant of the village given a farmer's,
     * woodcutter's or miner's job takes up the office and works as an actor of it
     * ({@link #WORK_OFFICES}); the village's gatherer actors keep their trade while it is wanted, take
     * up another when it is not, and go back to being villagers after a day with none. A villager
     * the census has not taken in yet works as a villager, as before. At night, and while the
     * village takes shelter, the gatherer actors go home to a bed ({@link #sendHome}) instead of
     * strolling the square with a tool in hand.
     */
    private Map<UUID, ResourceId> staff(Village village, Map<UUID, Assignment> staffed, Set<UUID> seen) {
        var candidates = unemployedAround(village).stream()
                .filter(villager -> !staffed.containsKey(villager.getUUID()))
                .collect(Collectors.toMap(Actor::getUUID, villager -> villager, (a, b) -> a, LinkedHashMap::new));
        var workers = gatherersOf(village).stream()
                .filter(actor -> !staffed.containsKey(actor.getUUID()))
                .collect(Collectors.toMap(Actor::getUUID, actor -> actor, (a, b) -> a, LinkedHashMap::new));
        long now = level.getGameTime();
        // The village's gatherers first: they hold their trade.
        var ids = new java.util.ArrayList<UUID>(workers.keySet());
        ids.addAll(candidates.keySet());
        ids.forEach(id -> {
            seen.add(id);
            idleSince.putIfAbsent(id, now);
        });
        var current = new HashMap<UUID, ResourceId>();
        assignments.forEach((id, assignment) -> {
            if (candidates.containsKey(id) || workers.containsKey(id)) {
                current.put(id, assignment.job());
            }
        });
        workers.forEach((id, actor) -> jobOf(actor).ifPresent(job -> current.putIfAbsent(id, job)));

        var usual = new LinkedHashMap<ResourceId, Integer>();
        List.of(BUILDER, FARMER, WOODCUTTER, MINER).forEach(job -> usual.put(job, trades.get(job).wanted().applyAsInt(village)));
        var jobs = new LinkedHashMap<>(WorkerAssignment.assign(usual, current, ids));
        draftForTheLand(village, usual, jobs, candidates, staffed);

        int quota = JobQuota.perTrade(VillageLevel.of(village), village.population());
        var extra = new LinkedHashMap<ResourceId, Integer>();
        // Farmers get the same idle-draft as woodcutters and miners (bug: they never did, so a big
        // village's farmer count stayed stuck at the economy's initial weighted split forever).
        extra.put(FARMER, Math.max(0, quota - count(jobs, FARMER)));
        extra.put(WOODCUTTER, Math.max(0, quota - count(jobs, WOODCUTTER)));
        extra.put(MINER, Math.max(0, quota - count(jobs, MINER)));
        extra.put(EXTRA_BUILDER, trades.get(EXTRA_BUILDER).wanted().applyAsInt(village));
        var veterans = ids.stream()
                .filter(id -> !jobs.containsKey(id))
                .filter(id -> now - idleSince.getOrDefault(id, now) >= JobQuota.IDLE_TICKS)
                .toList();
        jobs.putAll(WorkerAssignment.assign(extra, current, veterans));
        dischargeJobless(village, workers, jobs, now);

        var assigned = new HashMap<UUID, ResourceId>();
        boolean working = Walls.isWorkingHours(level.getDayTime());
        boolean shelter = sheltering.test(village);
        if (!working || shelter) {
            sendHome(village, workers.values());
        }
        if (!working) {
            return assigned; // RP.9: vanilla villagers never work at night; only our actors do
        }
        jobs.forEach((id, job) -> {
            var actor = workers.get(id);
            if (actor != null && shelter) {
                return;
            }
            if (actor != null) {
                retrade(village, actor, job);
            } else if (candidates.containsKey(id)) {
                actor = takeUp(village, candidates.get(id), job).orElse(null);
            } else {
                return;
            }
            UUID worker = actor != null ? actor.getUUID() : id;
            WorkerBody body = new ActorBody(actor != null ? actor : candidates.get(id));
            keepOrStart(village, worker, body, job).ifPresent(assignment -> {
                staffed.put(worker, assignment);
                assigned.put(worker, job);
            });
        });
        return assigned;
    }

    /**
     * Off work (night, or the village taking shelter) each gatherer walks to the free bed nearest
     * to where IT stands, not to whichever bed happens to be nearest the village's center: a
     * gatherer whose work keeps it on the far side of a big village goes home on that side too,
     * instead of every gatherer being funnelled, round-robin, onto the handful of beds closest to
     * the square (the walled-town bug: residents "amontoados" at the center every night, with or
     * without a house). While there are enough free beds each gets its own; once they run short,
     * beds are shared, always picked by the same rule (nearest to the gatherer).
     */
    private void sendHome(Village village, java.util.Collection<Actor> gatherers) {
        if (gatherers.isEmpty()) {
            return;
        }
        var homes = bedsOf(village);
        if (homes.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        var free = new java.util.ArrayList<>(homes);
        var inOrder = gatherers.stream().sorted(Comparator.comparing(Actor::getUUID)).toList();
        for (var actor : inOrder) {
            var at = actor.blockPosition();
            var pool = free.isEmpty() ? homes : free;
            var bed = pool.stream().min(Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(at))
                    .thenComparingLong(BlockPos::asLong)).orElseThrow();
            free.remove(bed);
            goHome(actor, new Position(bed.getX(), bed.getY(), bed.getZ()), now);
        }
    }

    /** Walks {@code actor} to {@code home}, or settles it there once it has arrived. */
    private void goHome(Actor actor, Position home, long now) {
        var body = new ActorBody(actor);
        if (body.isNear(home, HOME_REACH)) {
            actor.getNavigation().stop();
            actor.followOrdersUntil(now + HOME_ORDERS_TICKS);
        } else {
            body.walkTo(home);
        }
    }

    private List<BlockPos> bedsOf(Village village) {
        long now = level.getGameTime();
        var known = beds.get(village.id());
        if (known != null && now - known.at() < BEDS_TICKS && now >= known.at()) {
            return known.all();
        }
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        var all = level.getPoiManager().findAll(type -> type.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME),
                        pos -> true, centerPos, VILLAGE_RADIUS,
                        net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY)
                .sorted(Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(centerPos)).thenComparingLong(BlockPos::asLong))
                .toList();
        beds.put(village.id(), new Beds(now, all));
        return all;
    }

    /** The village's gatherer actors around (an inhabitant in a farmer's, woodcutter's or miner's office). */
    private List<Actor> gatherersOf(Village village) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        return level.getEntitiesOfClass(Actor.class, new AABB(centerPos).inflate(VILLAGE_RADIUS),
                        actor -> actor.isAlive() && actor.village().filter(village.id()::equals).isPresent()
                                && jobOf(actor).isPresent() && !offDuty.test(actor.getUUID()))
                .stream()
                .sorted(Comparator.comparingDouble((Actor actor) -> actor.blockPosition().distSqr(centerPos))
                        .thenComparing(Actor::getUUID))
                .toList();
    }

    /** The job of a gatherer actor's office. */
    private static Optional<ResourceId> jobOf(Actor actor) {
        return actor.persona().flatMap(office -> WORK_OFFICES.entrySet().stream()
                .filter(entry -> entry.getValue().equals(office))
                .map(Map.Entry::getKey)
                .findFirst());
    }

    /**
     * An inhabitant villager given a trade with tools takes up its office: an actor of it stands
     * where the villager stood. Empty (it works as a villager) for any other job, a villager the
     * census has not taken in, or an office whose persona is not loaded.
     */
    private Optional<Actor> takeUp(Village village, Actor villager, ResourceId job) {
        var office = WORK_OFFICES.get(job);
        if (office == null) {
            return Optional.empty();
        }
        var person = village.census().byBody(villager.getUUID())
                .filter(com.devscafe.citymustgrow.core.village.Inhabitant::living)
                .filter(inhabitant -> !inhabitant.serving());
        if (person.isEmpty()) {
            return Optional.empty();
        }
        return personas.get(office).map(persona -> {
            var actor = Offices.enlist(level, village, new Offices.Recruit(person.get(), villager), persona);
            serve(village, actor, persona);
            villages.save(village);
            return actor;
        });
    }

    /** A gatherer actor given another trade with tools takes up that office instead (same inhabitant). */
    private void retrade(Village village, Actor actor, ResourceId job) {
        var office = WORK_OFFICES.get(job);
        if (office == null || actor.persona().filter(office::equals).isPresent()) {
            return;
        }
        var person = village.census().byBody(actor.getUUID()).filter(com.devscafe.citymustgrow.core.village.Inhabitant::serving);
        personas.get(office).filter(persona -> person.isPresent()).ifPresent(persona -> {
            village.census().changeOffice(person.get().id(), office);
            actor.applyPersona(persona);
            serve(village, actor, persona);
            villages.save(village);
        });
    }

    private void serve(Village village, Actor actor, com.devscafe.citymustgrow.common.actor.Persona persona) {
        actor.serve(village.id(), village.name(), persona);
        village.census().byBody(actor.getUUID())
                .ifPresent(person -> actor.setCustomName(Offices.name(person, actor.getCustomName())));
        var center = village.site().center();
        actor.setHomeTo(new BlockPos(center.x(), center.y(), center.z()), WORKER_HOME_RADIUS);
    }

    /** A gatherer actor with no job for a day leaves its office: a villager again, with the trade it had. */
    private void dischargeJobless(Village village, Map<UUID, Actor> workers, Map<UUID, ResourceId> jobs, long now) {
        workers.forEach((id, actor) -> {
            if (jobs.containsKey(id)) {
                joblessSince.remove(id);
                return;
            }
            long since = joblessSince.computeIfAbsent(id, key -> now);
            if (now - since >= JobQuota.IDLE_TICKS && Offices.discharge(level, village, actor).isPresent()) {
                joblessSince.remove(id);
                villages.save(village);
            }
        });
    }

    /**
     * The land before the stalls ({@link LandFirst}): each land trade the village wants and nobody
     * holds takes one of its craftsmen around, who joins {@code candidates} with that job in
     * {@code jobs} and takes up the office like anyone unemployed.
     */
    private void draftForTheLand(Village village, Map<ResourceId, Integer> usual, Map<UUID, ResourceId> jobs,
                                 Map<UUID, Actor> candidates, Map<UUID, Assignment> staffed) {
        var land = new LinkedHashMap<ResourceId, Integer>();
        usual.forEach((job, count) -> {
            if (WORK_OFFICES.containsKey(job)) {
                land.put(job, count);
            }
        });
        var held = new LinkedHashMap<ResourceId, Integer>();
        jobs.values().forEach(job -> held.merge(job, 1, Integer::sum));
        var craftsmen = craftsmenAround(village).stream()
                .filter(actor -> !staffed.containsKey(actor.getUUID()))
                .flatMap(actor -> Townsfolk.tradeId(actor.getVillagerData().profession()).stream()
                        .map(trade -> new LandFirst.Craftsman<>(actor, trade)))
                .toList();
        LandFirst.draft(land, held, craftsmen, GoverningTrades.TRADES).forEach((actor, job) -> {
            candidates.put(actor.getUUID(), actor);
            jobs.put(actor.getUUID(), job);
        });
    }

    /** Grown-ups of the village around at a trade of their own: one of the people, in its census, not serving. */
    private List<Actor> craftsmenAround(Village village) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        return level.getEntitiesOfClass(Actor.class, new AABB(centerPos).inflate(VILLAGE_RADIUS),
                        actor -> actor.townsfolk() && Townsfolk.grown(actor) && !offDuty.test(actor.getUUID())
                                && !actor.getVillagerData().profession().is(VillagerProfession.NONE)
                                && village.census().byBody(actor.getUUID())
                                        .filter(com.devscafe.citymustgrow.core.village.Inhabitant::living)
                                        .filter(inhabitant -> !inhabitant.serving()).isPresent())
                .stream()
                .sorted(Comparator.comparingDouble((Actor actor) -> actor.blockPosition().distSqr(centerPos))
                        .thenComparing(Actor::getUUID))
                .toList();
    }

    private static int count(Map<UUID, ResourceId> jobs, ResourceId job) {
        return (int) jobs.values().stream().filter(job::equals).count();
    }

    /** The worker's current task if it is still doing this job, otherwise a fresh one. */
    private Optional<Assignment> keepOrStart(Village village, UUID worker, WorkerBody body, ResourceId job) {
        var existing = assignments.get(worker);
        if (existing != null && existing.job().equals(job) && !existing.task().finished()) {
            return Optional.of(existing);
        }
        return trades.get(job).start().apply(village, body).map(task -> new Assignment(job, task));
    }

    private List<Actor> unemployedAround(Village village) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        var box = new AABB(centerPos).inflate(VILLAGE_RADIUS);
        return level.getEntitiesOfClass(Actor.class, box, villager -> isUnemployedAdult(villager)
                        && !offDuty.test(villager.getUUID())).stream()
                .sorted(Comparator.comparingDouble((Actor villager) -> villager.blockPosition().distSqr(centerPos))
                        .thenComparing(Actor::getUUID))
                .toList();
    }

    /**
     * Adults with no profession that are not on their way to one: a villager whose brain found a free
     * workstation (a lectern, a cartography table...) is left to vanilla, or work would keep it busy
     * forever and it would never take the job (first playtest: no librarians, no cartographers).
     */
    private static boolean isUnemployedAdult(Actor villager) {
        return Townsfolk.grown(villager)
                && villager.getVillagerData().profession().is(VillagerProfession.NONE)
                && villager.jobSite().isEmpty();
    }
}
