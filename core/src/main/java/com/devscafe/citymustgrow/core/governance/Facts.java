package com.devscafe.citymustgrow.core.governance;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * What a royal village's day is judged by: how long its food lasts and whether it went hungry,
 * what happened to its safety these last days, its soldiers and its people.
 *
 * @param foodDays        whole days its stock feeds it ({@code Long.MAX_VALUE} with nobody to feed)
 * @param hungerDays      hungry days in a row ({@code Life#hungerDays})
 * @param villagersKilled villagers killed these last days
 * @param hostilesKilled  hostiles its guards killed these last days
 * @param buildingsDamaged buildings found damaged these last days
 * @param soldiers        its people in its defense
 * @param population      its people
 */
public record Facts(long foodDays, int hungerDays, long villagersKilled, long hostilesKilled, long buildingsDamaged,
                    int soldiers, int population) {

    /** The facts of {@code village} as it stands, its food counted by {@code diet}. */
    public static Facts of(Village village, Diet diet) {
        long need = diet.dailyNeed(village.population());
        long days = need == 0 ? Long.MAX_VALUE : diet.nutritionIn(village.stockpile()) / need;
        return new Facts(days, village.life().hungerDays(), village.lately(Incidents.Kind.VILLAGERS_KILLED),
                village.lately(Incidents.Kind.HOSTILES_KILLED), village.lately(Incidents.Kind.BUILDINGS_DAMAGED),
                village.census().inDefense(), village.population());
    }
}
