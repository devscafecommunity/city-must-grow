package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.common.info.VillageNews;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Damage repair (R3.12). While a village is under attack (alarm, threats or a raid) it only takes
 * note; {@link #SETTLE_TICKS} after the last attack it looks at every building it built
 * ({@link WorksSavedData}) against its template and, for the one with the most blocks gone
 * (blown up by a creeper, broken by a ravager), pays for what is missing and has its builder put
 * it back ({@link ConstructionService#repair}). Then it looks again, until nothing is missing or
 * it cannot pay (it tries again every minute). A block the template has where something else now
 * stands (a player's change) is not touched.
 */
public final class LevelRepairs {

    /** Villages are looked at once a second. */
    public static final long STEP_TICKS = 20;
    /** The village looks at the damage this long after the last attack (or the last repair). */
    public static final long SETTLE_TICKS = 200;
    /** A village that could not pay for a repair looks again a minute later. */
    static final long RETRY_TICKS = 1_200;

    /** A building with blocks gone: the placements of its template that are missing. */
    public record Damage(WorksSavedData.Work work, Blueprint blueprint, List<Placement> missing) {
    }

    private final ServerLevel level;
    private final VillageRepository villages;
    private final TemplateBlueprints blueprints;
    private final WorksSavedData works;
    private final Supplier<ConstructionService> service;
    private final Predicate<VillageId> underAttack;
    /** When each village damaged by an attack looks at its buildings next. */
    private final Map<VillageId, Long> lookAt = new HashMap<>();

    public LevelRepairs(ServerLevel level, VillageRepository villages, TemplateBlueprints blueprints,
                        Supplier<ConstructionService> service, Predicate<VillageId> underAttack) {
        this.level = level;
        this.villages = villages;
        this.blueprints = blueprints;
        this.works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
        this.service = service;
        this.underAttack = underAttack;
    }

    public WorksSavedData works() {
        return works;
    }

    /** Scheduler job. */
    public void step() {
        long now = level.getGameTime();
        for (var village : villages.all()) {
            if (!isActive(village)) {
                continue;
            }
            var id = village.id();
            if (underAttack.test(id)) {
                lookAt.put(id, now + SETTLE_TICKS);
                continue;
            }
            var when = lookAt.get(id);
            if (when == null || now < when || village.construction().isPresent()) {
                continue;
            }
            var outcome = repairWorst(village);
            if (outcome.isEmpty()) {
                lookAt.remove(id);
            } else {
                lookAt.put(id, now + (outcome.get() == Outcome.STARTED ? SETTLE_TICKS : RETRY_TICKS));
            }
        }
    }

    /** The village looks at its buildings now, as after an attack (debug, tests). */
    public void lookNow(VillageId village) {
        lookAt.put(village, level.getGameTime());
    }

    /** Starts repairing the most damaged building of the village; empty if nothing is missing. */
    public Optional<Outcome> repairWorst(Village village) {
        return inspect(village).stream()
                .max(Comparator.comparingInt((Damage damage) -> damage.missing().size()))
                .map(damage -> {
                    var outcome = service.get().repair(village, damage.work().lot(), damage.blueprint(),
                            damage.work().rotation(), damage.missing());
                    if (outcome == Outcome.STARTED) {
                        VillageNews.repairing(level, village, damage.work().lot().building());
                    }
                    return outcome;
                });
    }

    /** Every building of the village that is missing blocks of its template. */
    public List<Damage> inspect(Village village) {
        var lots = Set.copyOf(village.plan().lots());
        return works.of(village.id()).stream()
                .filter(work -> lots.contains(work.lot()))
                .flatMap(work -> damage(work).stream())
                .toList();
    }

    private Optional<Damage> damage(WorksSavedData.Work work) {
        return blueprints.find(work.blueprint()).flatMap(loaded -> {
            var blueprint = loaded.blueprint();
            var missing = new ArrayList<Placement>();
            for (var placement : blueprint.placements()) {
                if (placement.kind() != Placement.Kind.SOLID || !blueprint.items().containsKey(placement.state())) {
                    continue;
                }
                var at = Orientation.place(work.lot(), blueprint, work.rotation(), placement);
                var pos = new BlockPos(at.x(), at.y(), at.z());
                if (!level.isLoaded(pos)) {
                    return Optional.empty();
                }
                var current = level.getBlockState(pos);
                var target = LevelConstruction.turned(loaded.palette().get(placement.state()), work.rotation());
                if (!current.equals(target) && (current.isAir() || current.canBeReplaced())) {
                    missing.add(placement);
                }
            }
            return missing.isEmpty() ? Optional.empty() : Optional.of(new Damage(work, blueprint, List.copyOf(missing)));
        });
    }

    private boolean isActive(Village village) {
        var center = village.site().center();
        return level.isPositionEntityTicking(new BlockPos(center.x(), center.y(), center.z()));
    }
}
