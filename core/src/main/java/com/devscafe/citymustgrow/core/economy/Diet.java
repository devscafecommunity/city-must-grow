package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * What villagers eat: food resources with their nutrition points (vanilla villager food
 * values by default) and how many points each villager needs per day.
 */
public final class Diet {

    private final Map<ResourceId, Integer> nutrition;
    private final List<ResourceId> eatingOrder;
    private final int nutritionPerVillager;

    public Diet(Map<ResourceId, Integer> nutrition, int nutritionPerVillager) {
        this.nutrition = Map.copyOf(nutrition);
        this.nutritionPerVillager = nutritionPerVillager;
        this.eatingOrder = this.nutrition.keySet().stream()
                .sorted(Comparator.comparing((ResourceId food) -> this.nutrition.get(food))
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
    }

    public long dailyNeed(int population) {
        return (long) population * nutritionPerVillager;
    }

    public long nutritionIn(Stockpile stock) {
        return eatingOrder.stream().mapToLong(food -> stock.amount(food) * nutrition.get(food)).sum();
    }

    /**
     * Eats at least {@code points} of nutrition if available, whole items only, least nutritious
     * food first (so bread is kept while carrots rot). Returns the nutrition actually eaten.
     */
    public long eat(Stockpile stock, long points) {
        long eaten = 0;
        for (var food : eatingOrder) {
            int value = nutrition.get(food);
            long wanted = Math.max(0, (points - eaten + value - 1) / value);
            eaten += stock.withdrawUpTo(food, wanted) * value;
        }
        return eaten;
    }

    public Map<ResourceId, Integer> nutrition() {
        return nutrition;
    }

    public int nutritionPerVillager() {
        return nutritionPerVillager;
    }
}
