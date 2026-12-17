package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.craft.Crafts;
import com.devscafe.citymustgrow.core.defense.DefenseSettings;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.network.Windfalls;
import com.devscafe.citymustgrow.core.app.Progression;
import com.devscafe.citymustgrow.core.rules.LevelLadder;
import com.devscafe.citymustgrow.core.rules.Need;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import java.util.List;
import java.util.Map;

/**
 * Everything data packs define: the economy, the rule book, what building materials cost, the
 * kinds of buildings villages raise when they need them, how their defense and network are tuned,
 * what a village found in the world starts with ({@code founding}), its production chains
 * ({@code crafts}), the windfalls caravans bring, the levels a village climbs ({@code levels}) and the
 * needs its buildings answer ({@code needs}).
 */
public record WorldContent(Economy economy, RuleBook rules, MaterialCosts materials, List<BuildingType> buildings,
                           DefenseSettings defense, GuardRecruitment recruitment, NetworkSettings network,
                           Map<ResourceId, Long> founding, Crafts crafts, Windfalls windfalls, LevelLadder levels,
                           List<Need> needs) {

    public WorldContent {
        buildings = List.copyOf(buildings);
        founding = Map.copyOf(founding);
        needs = List.copyOf(needs);
    }

    /** Everything a village grows by: its needs, the buildings that answer them and the levels it climbs. */
    public Progression progression() {
        return new Progression(needs, buildings, levels);
    }

    /** Without levels nor needs: every village stays a hamlet and wants nothing. */
    public WorldContent(Economy economy, RuleBook rules, MaterialCosts materials, List<BuildingType> buildings,
                        DefenseSettings defense, GuardRecruitment recruitment, NetworkSettings network,
                        Map<ResourceId, Long> founding, Crafts crafts, Windfalls windfalls) {
        this(economy, rules, materials, buildings, defense, recruitment, network, founding, crafts, windfalls,
                LevelLadder.none(), List.of());
    }

    /** Without production chains or windfalls. */
    public WorldContent(Economy economy, RuleBook rules, MaterialCosts materials, List<BuildingType> buildings,
                        DefenseSettings defense, GuardRecruitment recruitment, NetworkSettings network,
                        Map<ResourceId, Long> founding) {
        this(economy, rules, materials, buildings, defense, recruitment, network, founding, Crafts.NONE, Windfalls.NONE);
    }

    /** No jobs, no food, no rules: what a server has before data packs are loaded. */
    public static WorldContent empty(int nutritionPerVillager) {
        return new WorldContent(new Economy(List.of(), new Diet(Map.of(), nutritionPerVillager)), RuleBook.empty(),
                MaterialCosts.NONE, List.of(), DefenseSettings.defaults(), GuardRecruitment.defaults(),
                NetworkSettings.defaults(), Map.of(), Crafts.NONE, Windfalls.NONE, LevelLadder.none(), List.of());
    }
}
