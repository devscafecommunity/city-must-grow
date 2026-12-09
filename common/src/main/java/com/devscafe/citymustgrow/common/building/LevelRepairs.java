package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.info.VillageNews;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.building.Style;
import com.devscafe.citymustgrow.core.building.Weathering;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Incidents;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

/**
 * Damage repair (R3.12). While a village is under attack (alarm, threats or a raid) it only takes
 * note; {@link #SETTLE_TICKS} after the last attack it looks at every building it built
 * ({@link WorksSavedData}) against its template and, for the one with the most blocks gone
 * (blown up by a creeper, broken by a ravager), pays for what is missing and has its builder put
 * it back ({@link ConstructionService#repair}). Then it looks again, until nothing is missing or
 * it cannot pay (it tries again every minute). A block the template has where something else now
 * stands (a player's change) is not touched, but for farmland trodden back into dirt: that is
 * damage too, and the crop put back on it would not stand.
 *
 * <p>Aesthetic decay (R2.14): in a village whose style weathers ({@link Style#weathering()}), once
 * a day a few stones of one of its buildings turn mossy or cracked ({@link Weathering}). A worn
 * block still counts as built: repairs leave it as it is.
 */
public final class LevelRepairs {

    /** Villages are looked at once a second. */
    public static final long STEP_TICKS = 20;
    /** How often villages are looked at for weathering (each wears once a day at most). */
    public static final long WEATHER_TICKS = 1_200;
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
    /** Villages attacked since they last looked at their buildings: the damage they find then is counted. */
    private final Set<VillageId> attacked = new java.util.HashSet<>();
    /** The day each village's buildings last weathered. */
    private final Map<VillageId, Long> weatheredOn = new HashMap<>();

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
                attacked.add(id);
                continue;
            }
            var when = lookAt.get(id);
            if (when == null || now < when || village.construction().isPresent()) {
                continue;
            }
            if (attacked.remove(id)) {
                // What the attack cost the village, for its need for security (Incidents).
                int damaged = inspect(village).size();
                if (damaged > 0) {
                    village.witness(Incidents.Kind.BUILDINGS_DAMAGED, damaged);
                    villages.save(village);
                }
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
                if (!placement.kind().builds() || !blueprint.items().containsKey(placement.state())) {
                    continue;
                }
                var at = Orientation.place(work.lot(), blueprint, work.rotation(), placement);
                var pos = new BlockPos(at.x(), at.y(), at.z());
                if (!level.isLoaded(pos)) {
                    return Optional.empty();
                }
                var current = level.getBlockState(pos);
                var target = LevelConstruction.turned(loaded.palette().get(placement.state()), work.rotation());
                if (!current.equals(target) && (current.isAir() || current.canBeReplaced())
                        || BuildingInspection.trodden(target, current)) {
                    missing.add(placement);
                }
            }
            return missing.isEmpty() ? Optional.empty() : Optional.of(new Damage(work, blueprint, List.copyOf(missing)));
        });
    }

    /** Scheduler job (R2.14): villages whose style weathers wear a little, once a day. Returns the blocks worn. */
    public int weather() {
        long day = level.getGameTime() / GameTime.TICKS_PER_DAY;
        int worn = 0;
        for (var village : villages.all()) {
            if (!isActive(village) || weatheredOn.getOrDefault(village.id(), Long.MIN_VALUE) >= day
                    || blueprints.styles().of(village).filter(Style::weathering).isEmpty()) {
                continue;
            }
            weatheredOn.put(village.id(), day);
            worn += weather(village, day);
        }
        return worn;
    }

    /** Wears a few stones of one of the village's buildings, chosen by the day. */
    public int weather(Village village, long day) {
        var lots = Set.copyOf(village.plan().lots());
        var built = works.of(village.id()).stream().filter(work -> lots.contains(work.lot())).toList();
        if (built.isEmpty()) {
            return 0;
        }
        long salt = village.id().value().getLeastSignificantBits() ^ day;
        var work = built.get(Math.floorMod(Look.noise(0, 0, 0, salt), built.size()));
        return blueprints.find(work.blueprint()).map(loaded -> {
            var placements = loaded.blueprint().placements();
            int worn = 0;
            for (int attempt = 0; attempt < Weathering.TRIES_PER_DAY && !placements.isEmpty(); attempt++) {
                long noise = Look.noise(attempt, 1, 2, salt);
                var placement = placements.get(Math.floorMod(noise, placements.size()));
                if (!placement.kind().builds()) {
                    continue;
                }
                var at = Orientation.place(work.lot(), loaded.blueprint(), work.rotation(), placement);
                var pos = new BlockPos(at.x(), at.y(), at.z());
                if (!level.isLoaded(pos)) {
                    continue;
                }
                var current = level.getBlockState(pos);
                // Only what the village built wears, never what a player put there since.
                if (!current.is(loaded.palette().get(placement.state()).getBlock())) {
                    continue;
                }
                var key = BuiltInRegistries.BLOCK.getKey(current.getBlock());
                var into = Weathering.worn(ResourceId.of(key.getNamespace(), key.getPath()), Look.noise(attempt, 3, 4, salt))
                        .flatMap(id -> BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath(id.namespace(), id.path())));
                if (into.isPresent()) {
                    level.setBlock(pos, into.get().withPropertiesOf(current), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
                    worn++;
                }
            }
            return worn;
        }).orElse(0);
    }

    private boolean isActive(Village village) {
        var center = village.site().center();
        return level.isPositionEntityTicking(new BlockPos(center.x(), center.y(), center.z()));
    }
}
