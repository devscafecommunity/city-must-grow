package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.defense.DefenseSettings;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import java.util.List;
import java.util.Map;

/**
 * Everything data packs define: the economy, the rule book, what building materials cost, the
 * kinds of buildings villages raise when they need them, how their defense and network are tuned,
 * and what a village found in the world starts with ({@code founding}).
 */
public record WorldContent(Economy economy, RuleBook rules, MaterialCosts materials, List<BuildingType> buildings,
                           DefenseSettings defense, GuardRecruitment recruitment, NetworkSettings network,
                           Map<ResourceId, Long> founding) {

    public WorldContent {
        buildings = List.copyOf(buildings);
        founding = Map.copyOf(founding);
    }

    /** No jobs, no food, no rules: what a server has before data packs are loaded. */
    public static WorldContent empty(int nutritionPerVillager) {
        return new WorldContent(new Economy(List.of(), new Diet(Map.of(), nutritionPerVillager)), RuleBook.empty(),
                MaterialCosts.NONE, List.of(), DefenseSettings.defaults(), GuardRecruitment.defaults(),
                NetworkSettings.defaults(), Map.of());
    }
}
