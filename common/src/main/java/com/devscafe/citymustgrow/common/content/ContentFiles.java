package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.common.content.ContentCodecs.BuildingSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.FoodSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.JobSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.MaterialCostSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.RuleSpec;
import java.util.Map;
import net.minecraft.resources.Identifier;

/** The parsed data pack files, by id, before they are assembled into {@link WorldContent}. */
record ContentFiles(Map<Identifier, JobSpec> jobs, Map<Identifier, FoodSpec> foods, Map<Identifier, RuleSpec> rules,
                    Map<Identifier, MaterialCostSpec> materials, Map<Identifier, BuildingSpec> buildings) {

    static final ContentFiles NONE = new ContentFiles(Map.of(), Map.of(), Map.of(), Map.of(), Map.of());

    ContentFiles withRules(Map<Identifier, RuleSpec> rules) {
        return new ContentFiles(jobs, foods, rules, materials, buildings);
    }

    ContentFiles withMaterials(Map<Identifier, MaterialCostSpec> materials) {
        return new ContentFiles(jobs, foods, rules, materials, buildings);
    }

    ContentFiles withBuildings(Map<Identifier, BuildingSpec> buildings) {
        return new ContentFiles(jobs, foods, rules, materials, buildings);
    }
}
