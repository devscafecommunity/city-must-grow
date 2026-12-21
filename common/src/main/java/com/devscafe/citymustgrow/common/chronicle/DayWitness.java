package com.devscafe.citymustgrow.common.chronicle;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.core.chronicle.Fallen;
import com.devscafe.citymustgrow.core.chronicle.Sky;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Writes what a village sees in its day into its ledger ({@link ChronicleSavedData}), for the
 * chronicle to tell at reading time: the sky and how the village fares, looked at every
 * {@link #LOOK_TICKS} while its center is loaded; the foes its watch saw come and those its guards
 * struck down; and each of its people who died, by name, whether a soldier, and how.
 */
public final class DayWitness {

    /** The foe a bandit band's man is told as, whatever body he wears. */
    public static final String BANDIT = "citymustgrow:bandit";

    /** A village in sight is looked at this often (a minute). */
    public static final int LOOK_TICKS = 1200;
    /** The day-time span that is night: from dusk, when monsters come, to dawn. */
    static final long DUSK = 13_000;
    static final long DAWN = 23_000;

    /** How a death that no foe dealt is told, by the first tag its damage has. */
    private static final List<Map.Entry<TagKey<DamageType>, String>> CAUSES = List.of(
            Map.entry(DamageTypeTags.IS_FALL, Fallen.FALL),
            Map.entry(DamageTypeTags.IS_DROWNING, Fallen.WATER),
            Map.entry(DamageTypeTags.IS_FIRE, Fallen.FIRE));

    /** The weather, the worst first. */
    private static final List<Map.Entry<java.util.function.Predicate<ServerLevel>, Sky>> SKIES = List.of(
            Map.entry(ServerLevel::isThundering, Sky.THUNDER), Map.entry(ServerLevel::isRaining, Sky.RAIN));

    private DayWitness() {
    }

    /** Every village of the dimension whose center is loaded is looked at: its sky and how it fares. */
    public static void look(DimensionRuntime dimension) {
        var level = dimension.level();
        var sky = sky(level);
        var days = ChronicleSavedData.of(level);
        for (var village : dimension.villages().all()) {
            if (level.isLoaded(center(village))) {
                var condition = dimension.growth().condition(village).key();
                days.note(village.id(), village.day(), day -> day.under(sky).faring(condition, village.population()));
            }
        }
    }

    /** The weather over the dimension. */
    static Sky sky(ServerLevel level) {
        return SKIES.stream().filter(sky -> sky.getKey().test(level)).map(Map.Entry::getValue).findFirst().orElse(Sky.CLEAR);
    }

    /**
     * Foes came into the sight of {@code village}'s watch ({@code newcomers}, each counted once) and
     * its guards struck down {@code repelled}.
     */
    public static void sighted(ServerLevel level, Village village, Collection<? extends Entity> newcomers, long repelled) {
        if (newcomers.isEmpty() && repelled <= 0) {
            return;
        }
        var kinds = new TreeMap<String, Long>();
        newcomers.forEach(foe -> kinds.merge(kind(foe), 1L, Long::sum));
        boolean night = night(level.getDayTime());
        ChronicleSavedData.of(level).note(village.id(), village.day(), day -> {
            var seen = day.repelled(repelled);
            for (var kind : kinds.entrySet()) {
                seen = seen.sighted(kind.getKey(), kind.getValue(), night);
            }
            return seen;
        });
    }

    /** Whether {@code dayTime} is night, when the monsters come. */
    static boolean night(long dayTime) {
        long time = Math.floorMod(dayTime, 24_000L);
        return time >= DUSK && time < DAWN;
    }

    /** One died: if they were one of a village's people, the village writes who, and how. */
    public static void died(LivingEntity victim, DamageSource source) {
        if (!(victim.level() instanceof ServerLevel level)) {
            return;
        }
        for (var village : level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all()) {
            var person = village.census().byBody(victim.getUUID());
            if (person.isPresent() && person.get().living()) {
                var fallen = new Fallen(person.get().fullName(), person.get().soldier(), cause(source));
                ChronicleSavedData.of(level).note(village.id(), village.day(), day -> day.fell(fallen));
                return;
            }
        }
    }

    /** How a death is told: the foe that dealt it, by its id, or the kind of harm. */
    static String cause(DamageSource source) {
        var foe = source.getEntity();
        if (foe != null) {
            return kind(foe);
        }
        if (source.is(DamageTypes.STARVE)) {
            return Fallen.HUNGER;
        }
        return CAUSES.stream().filter(cause -> source.is(cause.getKey())).map(Map.Entry::getValue).findFirst()
                .orElse(Fallen.MISFORTUNE);
    }

    /** What the chronicle calls a foe: its type's id, or {@code citymustgrow:bandit} for an outlaw of ours (decision bandidos). */
    public static String kind(Entity entity) {
        return com.devscafe.citymustgrow.common.actor.Foes.outlaw(entity) ? BANDIT
                : BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    private static BlockPos center(Village village) {
        var center = village.site().center();
        return new BlockPos(center.x(), center.y(), center.z());
    }
}
