package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.info.VillageNews;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.app.GrowthCouncil;
import com.devscafe.citymustgrow.core.app.VillageGrowth;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Villages near a player decide on their own what to build. Their beds are recounted from the
 * world's home POIs first (villages founded without a bell, and every finished house, change
 * them), then, at most once a day ({@link GrowthCouncil}), the most urgent need of the data pack
 * building types is started from a vanilla template.
 */
public final class LevelGrowth {

    /** How often active villages recount their beds and may hold their daily council. */
    public static final long CHECK_PERIOD_TICKS = 1_200;

    private final ServerLevel level;
    private final VillageRepository villages;
    private final TemplateBlueprints blueprints;
    private final Supplier<WorldContent> content;
    private final LotPlanner planner;
    private final LevelTerrain terrain;
    private final GrowthCouncil council = new GrowthCouncil();
    private final Map<VillageId, List<VillageGrowth.Attempt>> lastDecision = new HashMap<>();
    /** Materials of the most urgent building each village could not afford at its last decision. */
    private final Map<VillageId, Map<MaterialKey, Long>> wanted = new HashMap<>();

    public LevelGrowth(ServerLevel level, VillageRepository villages, TemplateBlueprints blueprints,
                       Supplier<WorldContent> content, LotPlanner planner) {
        this.level = level;
        this.villages = villages;
        this.blueprints = blueprints;
        this.content = content;
        this.planner = planner;
        this.terrain = new LevelTerrain(level);
    }

    /** Scheduler job: every active village recounts its beds; one whose daily council is due decides. */
    public void check() {
        var active = villages.all().stream().filter(this::isActive).toList();
        active.forEach(this::countHomes);
        council.nextToMeet(active.stream().map(Village::id).toList(), level.getGameTime())
                .flatMap(id -> active.stream().filter(village -> village.id().equals(id)).findFirst())
                .ifPresent(this::decide);
    }

    /** Recounts the village's beds from the home POIs around its center. */
    public void countHomes(Village village) {
        int homes = SettlementScanner.homesAround(level, toBlockPos(village));
        if (homes != village.homes()) {
            village.updateHomes(homes);
            villages.save(village);
        }
    }

    public List<BuildingType> needs(Village village) {
        var loaded = content.get();
        return VillageGrowth.needs(village, loaded.buildings(), loaded.economy().diet());
    }

    /** Decides now, whatever the day: tries the village's needs until one building starts. */
    public List<VillageGrowth.Attempt> decide(Village village) {
        var loaded = content.get();
        var service = new ConstructionService(villages, planner, loaded.materials(), new LevelItemGroups());
        VillageGrowth.Starter starter = (target, type, template) -> blueprints.find(template)
                .map(found -> service.start(target, type.id(), found.blueprint(), terrain))
                .orElse(Outcome.NO_TEMPLATE);
        var attempts = VillageGrowth.grow(village, loaded.buildings(), loaded.economy().diet(), starter);
        attempts.forEach(attempt -> log(village, attempt));
        tell(village, attempts);
        lastDecision.put(village.id(), attempts);
        rememberWanted(village, attempts, loaded);
        return attempts;
    }

    /**
     * The market wants the materials of the most urgent building the village could not afford
     * (Phase 4 demand); once something starts, or nothing was short of materials, it wants none.
     */
    private void rememberWanted(Village village, List<VillageGrowth.Attempt> attempts, WorldContent loaded) {
        boolean started = attempts.stream().anyMatch(attempt -> attempt.outcome() == Outcome.STARTED);
        var unaffordable = started ? Optional.<VillageGrowth.Attempt>empty() : attempts.stream()
                .filter(attempt -> attempt.outcome() == Outcome.CANNOT_AFFORD).findFirst();
        unaffordable.flatMap(attempt -> blueprints.find(attempt.template()))
                .map(found -> loaded.materials().costOf(found.blueprint().bill()))
                .ifPresentOrElse(cost -> wanted.put(village.id(), Map.copyOf(cost)), () -> wanted.remove(village.id()));
    }

    /** What the village's market wants in stock for its next building (empty if nothing). */
    public Map<MaterialKey, Long> materialsWanted(VillageId village) {
        return wanted.getOrDefault(village, Map.of());
    }

    /** What the village tried at its last decision since the server started (empty if none). */
    public List<VillageGrowth.Attempt> lastDecision(VillageId village) {
        return lastDecision.getOrDefault(village, List.of());
    }

    /** Players in the village hear what it starts, or what it wants to build but lacks materials for. */
    private void tell(Village village, List<VillageGrowth.Attempt> attempts) {
        attempts.stream().filter(attempt -> attempt.outcome() == Outcome.STARTED).findFirst()
                .ifPresentOrElse(started -> VillageNews.started(level, village, started.building()),
                        () -> attempts.stream().filter(attempt -> attempt.outcome() == Outcome.CANNOT_AFFORD).findFirst()
                                .ifPresent(wanted -> VillageNews.wants(level, village, wanted.building())));
    }

    private static void log(Village village, VillageGrowth.Attempt attempt) {
        if (attempt.outcome() == Outcome.STARTED) {
            CityMustGrow.LOG.info("{} starts a {} ({})", village.name(), attempt.building(), attempt.template());
        } else {
            CityMustGrow.LOG.debug("{} cannot build a {} ({}): {}", village.name(), attempt.building(), attempt.template(),
                    attempt.outcome());
        }
    }

    private boolean isActive(Village village) {
        return level.isPositionEntityTicking(toBlockPos(village));
    }

    private static BlockPos toBlockPos(Village village) {
        var center = village.site().center();
        return new BlockPos(center.x(), center.y(), center.z());
    }
}
