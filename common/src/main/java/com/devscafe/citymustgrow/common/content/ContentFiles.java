package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.common.content.ContentCodecs.BuildingSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.LevelSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.ChainSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.DefenseSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.FoodSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.FoundingSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.JobSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.MaterialCostSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.RuleSpec;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.network.Windfalls;
import java.util.Map;
import net.minecraft.resources.Identifier;

/** The parsed data pack files, by id, before they are assembled into {@link WorldContent}. */
record ContentFiles(Map<Identifier, JobSpec> jobs, Map<Identifier, FoodSpec> foods, Map<Identifier, RuleSpec> rules,
                    Map<Identifier, MaterialCostSpec> materials, Map<Identifier, BuildingSpec> buildings,
                    Map<Identifier, DefenseSpec> defense, Map<Identifier, NetworkSettings> network,
                    Map<Identifier, FoundingSpec> founding, Map<Identifier, ChainSpec> chains,
                    Map<Identifier, Windfalls> windfalls, Map<Identifier, LevelSpec> levels) {

    static final ContentFiles NONE = new ContentFiles(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of(), Map.of(), Map.of(), Map.of());

    ContentFiles withLevels(Map<Identifier, LevelSpec> levels) {
        return new ContentFiles(jobs, foods, rules, materials, buildings, defense, network, founding, chains, windfalls, levels);
    }

    ContentFiles withRules(Map<Identifier, RuleSpec> rules) {
        return new ContentFiles(jobs, foods, rules, materials, buildings, defense, network, founding, chains, windfalls, levels);
    }

    ContentFiles withMaterials(Map<Identifier, MaterialCostSpec> materials) {
        return new ContentFiles(jobs, foods, rules, materials, buildings, defense, network, founding, chains, windfalls, levels);
    }

    ContentFiles withBuildings(Map<Identifier, BuildingSpec> buildings) {
        return new ContentFiles(jobs, foods, rules, materials, buildings, defense, network, founding, chains, windfalls, levels);
    }

    ContentFiles withNetwork(Map<Identifier, NetworkSettings> network,
                    Map<Identifier, FoundingSpec> founding, Map<Identifier, ChainSpec> chains,
                    Map<Identifier, Windfalls> windfalls) {
        return new ContentFiles(jobs, foods, rules, materials, buildings, defense, network, founding, chains, windfalls, levels);
    }

    ContentFiles withFounding(Map<Identifier, FoundingSpec> founding) {
        return new ContentFiles(jobs, foods, rules, materials, buildings, defense, network, founding, chains, windfalls, levels);
    }

    ContentFiles withDefense(Map<Identifier, DefenseSpec> defense) {
        return new ContentFiles(jobs, foods, rules, materials, buildings, defense, network, founding, chains, windfalls, levels);
    }
}
