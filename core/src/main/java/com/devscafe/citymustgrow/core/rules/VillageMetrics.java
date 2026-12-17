package com.devscafe.citymustgrow.core.rules;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Grades;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.ToDoubleFunction;

/**
 * The metrics a rule can read about a village. Plain names come from a table; families such as
 * {@code stock.<resource>} and {@code workers.<job>} are resolved by prefix. Of a kind of building,
 * {@code buildings.<id>} counts the lots (the one going up too: what the village already decided)
 * and {@code built.<id>} only those that stand, a building of a higher grade counting for its
 * lower ones ({@link Grades}: a {@code forge_3} is a {@code forge}); the town hall's are of any grade
 * ({@link VillageLevel#townHalls}), a manor and a castle being the town hall too. {@code hostiles_seen}, {@code hostiles_killed},
 * {@code villagers_killed} and {@code buildings_damaged} count the last few days ({@link Incidents}).
 */
public final class VillageMetrics implements Metrics {

    /** {@code food_days} for a village with no one to feed. */
    public static final double PLENTY_OF_DAYS = 1_000;

    private record Context(Village village, Diet diet) {
    }

    private static final Map<String, ToDoubleFunction<Context>> NAMED = Map.ofEntries(
            Map.entry("population", c -> c.village().population()),
            Map.entry("homes", c -> c.village().homes()),
            Map.entry("free_homes", c -> Math.max(0, c.village().homes() - c.village().population())),
            Map.entry("food", c -> c.diet().nutritionIn(c.village().stockpile())),
            Map.entry("food_days", c -> foodDays(c.village(), c.diet())),
            Map.entry("storage", c -> Storage.capacity(c.village())),
            Map.entry("storage_full", c -> Storage.pressed(c.village())),
            Map.entry("level", c -> c.village().level()),
            Map.entry("prosperity", c -> Prosperity.of(c.village(), c.diet()).total()),
            Map.entry("day", c -> GameTime.day(c.village().simulatedUntil())),
            Map.entry(Incidents.Kind.HOSTILES_SEEN.key(), c -> c.village().lately(Incidents.Kind.HOSTILES_SEEN)),
            Map.entry(Incidents.Kind.HOSTILES_KILLED.key(), c -> c.village().lately(Incidents.Kind.HOSTILES_KILLED)),
            Map.entry(Incidents.Kind.VILLAGERS_KILLED.key(), c -> c.village().lately(Incidents.Kind.VILLAGERS_KILLED)),
            Map.entry(Incidents.Kind.BUILDINGS_DAMAGED.key(), c -> c.village().lately(Incidents.Kind.BUILDINGS_DAMAGED)));

    private static final Map<String, BiFunction<Context, ResourceId, Double>> FAMILIES = Map.of(
            "stock.", (c, id) -> (double) c.village().stockpile().amount(id),
            "workers.", (c, id) -> (double) c.village().workforce().workers(id),
            "buildings.", (c, id) -> (double) (id.equals(VillageLevel.TOWN_HALL) ? VillageLevel.townHallLots(c.village())
                    : c.village().plan().lots().stream().filter(lot -> Grades.counts(lot.building(), id)).count()),
            "built.", (c, id) -> (double) (id.equals(VillageLevel.TOWN_HALL) ? VillageLevel.townHalls(c.village())
                    : standing(c.village(), id)));

    private final Context context;

    private VillageMetrics(Context context) {
        this.context = context;
    }

    public static VillageMetrics of(Village village, Diet diet) {
        return new VillageMetrics(new Context(village, diet));
    }

    public static boolean isKnown(String name) {
        return NAMED.containsKey(name) || FAMILIES.keySet().stream().anyMatch(prefix -> isFamilyMember(name, prefix));
    }

    @Override
    public boolean knows(String name) {
        return isKnown(name);
    }

    @Override
    public double value(String name) {
        var named = NAMED.get(name);
        if (named != null) {
            return named.applyAsDouble(context);
        }
        return FAMILIES.entrySet().stream()
                .filter(family -> isFamilyMember(name, family.getKey()))
                .findFirst()
                .map(family -> family.getValue().apply(context, memberId(name, family.getKey())))
                .orElseThrow(() -> new IllegalArgumentException("unknown metric: " + name));
    }

    private static ResourceId memberId(String name, String prefix) {
        return ResourceId.parse(name.substring(prefix.length()));
    }

    private static boolean isFamilyMember(String name, String prefix) {
        if (!name.startsWith(prefix)) {
            return false;
        }
        try {
            ResourceId.parse(name.substring(prefix.length()));
            return true;
        } catch (IllegalArgumentException invalidId) {
            return false;
        }
    }

    /** The village's standing buildings that count as an {@code id} ({@link Grades#counts}): none going up. */
    private static long standing(Village village, ResourceId id) {
        var rising = village.underway();
        return village.plan().lots().stream().filter(lot -> Grades.counts(lot.building(), id))
                .filter(lot -> rising.filter(lot::equals).isEmpty()).count();
    }

    /** Days the village's food lasts at what its people eat; {@link #PLENTY_OF_DAYS} with no one to feed. */
    public static double foodDays(Village village, Diet diet) {
        long need = diet.dailyNeed(village.population());
        return need == 0 ? PLENTY_OF_DAYS : (double) diet.nutritionIn(village.stockpile()) / need;
    }
}
