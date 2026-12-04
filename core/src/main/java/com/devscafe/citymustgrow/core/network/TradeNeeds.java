package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.JobDefinition;
import com.devscafe.citymustgrow.core.economy.Yield;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * What a village can spare and what it lacks, read from its stock and its mouths to feed.
 *
 * <p>Food is counted in nutrition points (any food feeds): a village keeps
 * {@link NetworkSettings#foodKeepDays()} days of it and asks for up to
 * {@link NetworkSettings#foodWantDays()}. Materials are the other goods the economy's jobs produce
 * (logs, stone...): a village keeps {@link NetworkSettings#materialKeep()} of each and asks for up to
 * {@link NetworkSettings#materialWant()}. Anything else (a player's diamonds) is never traded.
 * A village that cannot afford its next building also asks for (and keeps) what it lacks for it
 * ({@code works}): trade feeds construction.
 */
public final class TradeNeeds {

    private final Diet diet;
    private final List<ResourceId> foodsByValue;
    private final List<ResourceId> materials;
    private final NetworkSettings settings;
    private final BiFunction<Village, ResourceId, Long> works;

    private TradeNeeds(Diet diet, List<ResourceId> materials, NetworkSettings settings,
                       BiFunction<Village, ResourceId, Long> works) {
        this.diet = diet;
        this.materials = List.copyOf(materials);
        this.settings = settings;
        this.works = works;
        this.foodsByValue = diet.nutrition().keySet().stream()
                .sorted(Comparator.comparing((ResourceId food) -> -diet.nutrition().get(food))
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
    }

    public static TradeNeeds of(Economy economy, NetworkSettings settings) {
        return of(economy, settings, (village, material) -> 0L);
    }

    /** @param works units of a material the village's next building still lacks */
    public static TradeNeeds of(Economy economy, NetworkSettings settings, BiFunction<Village, ResourceId, Long> works) {
        var diet = economy.diet();
        var materials = economy.jobs().stream()
                .map(JobDefinition::yields)
                .flatMap(List::stream)
                .map(Yield::resource)
                .filter(resource -> !diet.nutrition().containsKey(resource))
                .distinct()
                .sorted()
                .toList();
        return new TradeNeeds(diet, materials, settings, works);
    }

    /** Foods, most nutritious first: a caravan's room is best used by bread, not carrots. */
    List<ResourceId> foodsByValue() {
        return foodsByValue;
    }

    List<ResourceId> materials() {
        return materials;
    }

    int nutrition(ResourceId food) {
        return diet.nutrition().get(food);
    }

    /** Nutrition points above the village's own reserve. */
    long foodSurplus(Village village) {
        return Math.max(0, diet.nutritionIn(village.stockpile()) - reserve(village, settings.foodKeepDays()));
    }

    /** Nutrition points the village is short of, counting food already on its way. */
    long foodShortfall(Village village, Map<ResourceId, Long> incoming) {
        long onTheWay = foodsByValue.stream().mapToLong(food -> incoming.getOrDefault(food, 0L) * nutrition(food)).sum();
        return Math.max(0, reserve(village, settings.foodWantDays()) - diet.nutritionIn(village.stockpile()) - onTheWay);
    }

    long materialSurplus(Village village, ResourceId material) {
        long keep = Math.max(settings.materialKeep(), works.apply(village, material));
        return Math.max(0, village.stockpile().amount(material) - keep);
    }

    long materialShortfall(Village village, ResourceId material, Map<ResourceId, Long> incoming) {
        long want = Math.max(settings.materialWant(), works.apply(village, material));
        return Math.max(0, want - village.stockpile().amount(material) - incoming.getOrDefault(material, 0L));
    }

    private long reserve(Village village, int days) {
        return days * diet.dailyNeed(village.population());
    }
}
