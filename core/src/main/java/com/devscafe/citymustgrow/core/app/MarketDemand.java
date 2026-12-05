package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.ItemGroups;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.trade.MarketInterest;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Map;

/**
 * What a village wants to have in stock beyond a good's data-pack target, so its prices follow its
 * real needs: the materials of the building it needs most but cannot afford yet ({@code wanted},
 * from its last growth decision), and for food its
 * share of {@link #FOOD_DAYS} days of eating. A wanted good is dearer (the village pays more for it
 * and sells it less readily) until the stock covers the need.
 */
public final class MarketDemand {

    /** Days of food the village wants in stock, shared between the foods it eats. */
    public static final int FOOD_DAYS = 3;

    private MarketDemand() {
    }

    public static long of(Village village, ResourceId item, Map<MaterialKey, Long> wanted, Diet diet,
                          ItemGroups groups) {
        return forBuildings(wanted, item, groups) + forFood(village, item, diet);
    }

    /** Units of {@code item} the building the village cannot afford yet still needs (items and tags). */
    public static long forBuildings(Map<MaterialKey, Long> wanted, ResourceId item, ItemGroups groups) {
        return wanted.entrySet().stream()
                .filter(want -> switch (want.getKey()) {
                    case MaterialKey.Item one -> one.id().equals(item);
                    case MaterialKey.Tag tag -> groups.contains(tag.id(), item);
                })
                .mapToLong(want -> want.getValue())
                .sum();
    }

    /**
     * How much the village cares for {@code item} when a player sells it ({@link MarketInterest}):
     * the materials its wanted building still lacks beyond the stock, else food (the hungrier the
     * village the more), else a rare good by its {@code rarity}.
     */
    public static MarketInterest interest(Village village, ResourceId item, Map<MaterialKey, Long> wanted, Diet diet,
                                          ItemGroups groups, double rarity) {
        long stock = village.stockpile().amount(item);
        long buildingMissing = Math.max(0, forBuildings(wanted, item, groups) - stock);
        Integer nutrition = diet.nutrition().get(item);
        boolean food = nutrition != null && nutrition > 0;
        long need = diet.dailyNeed(village.population());
        double foodDays = need == 0 ? MarketInterest.PLENTY_OF_FOOD_DAYS : (double) diet.nutritionIn(village.stockpile()) / need;
        long foodMissing = food ? Math.max(0, forFood(village, item, diet) - stock) : 0;
        return MarketInterest.of(buildingMissing, food, foodMissing, foodDays, rarity);
    }

    static long forFood(Village village, ResourceId item, Diet diet) {
        Integer nutrition = diet.nutrition().get(item);
        if (nutrition == null || nutrition <= 0) {
            return 0;
        }
        long points = FOOD_DAYS * diet.dailyNeed(village.population());
        long share = (long) nutrition * diet.nutrition().size();
        return (points + share - 1) / share;
    }
}
