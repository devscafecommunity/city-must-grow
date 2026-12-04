package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.content.ContentCodecs.FoodSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.JobSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.MaterialCostSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.RuleSpec;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.JobDefinition;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.economy.Yield;
import com.devscafe.citymustgrow.core.rules.Rule;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import com.devscafe.citymustgrow.core.rules.VillageMetrics;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;

/** Reads the data pack folders and assembles a {@link WorldContent}. */
public final class ContentLoader {

    public static final FileToIdConverter JOBS = FileToIdConverter.json("citymustgrow/job");
    public static final FileToIdConverter FOODS = FileToIdConverter.json("citymustgrow/food");
    public static final FileToIdConverter RULES = FileToIdConverter.json("citymustgrow/rule");
    public static final FileToIdConverter MATERIAL_COSTS = FileToIdConverter.json("citymustgrow/material_cost");

    private ContentLoader() {
    }

    /**
     * Files that do not parse are logged and skipped by vanilla; rules that parse but read
     * unknown metrics are reported to {@code problems} and skipped too.
     */
    public static WorldContent load(ResourceManager resources, int nutritionPerVillager, Consumer<String> problems) {
        var jobs = scan(resources, JOBS, ContentCodecs.JOB);
        var foods = scan(resources, FOODS, ContentCodecs.FOOD);
        var rules = scan(resources, RULES, ContentCodecs.RULE);
        var materials = scan(resources, MATERIAL_COSTS, ContentCodecs.MATERIAL_COST);
        return assemble(jobs, foods, rules, materials, nutritionPerVillager, problems);
    }

    static WorldContent assemble(Map<Identifier, JobSpec> jobs, Map<Identifier, FoodSpec> foods,
                                 Map<Identifier, RuleSpec> rules, Map<Identifier, MaterialCostSpec> materials,
                                 int nutritionPerVillager, Consumer<String> problems) {
        var definitions = sorted(jobs).entrySet().stream()
                .map(entry -> new JobDefinition(entry.getKey(), entry.getValue().weight(), yields(entry.getValue())))
                .toList();
        var nutrition = new HashMap<ResourceId, Integer>();
        sorted(foods).forEach((id, food) -> nutrition.put(id, food.nutrition()));
        var book = RuleBook.ofValid(sorted(rules).entrySet().stream()
                .map(entry -> new Rule(entry.getKey(), entry.getValue().when(), entry.getValue().actions(),
                        entry.getValue().priority(), entry.getValue().cooldown()))
                .toList(), VillageMetrics::isKnown, problems);
        return new WorldContent(new Economy(definitions, new Diet(nutrition, nutritionPerVillager)), book,
                materialCosts(materials));
    }

    /** All cost files merged in id order: a later file overrides an item's cost from an earlier one. */
    private static MaterialCosts materialCosts(Map<Identifier, MaterialCostSpec> files) {
        var costs = new TreeMap<ResourceId, Map<MaterialKey, Double>>();
        sorted(files).values().forEach(file -> costs.putAll(file.costs()));
        return new MaterialCosts(costs);
    }

    private static List<Yield> yields(JobSpec job) {
        return new TreeMap<>(job.yields()).entrySet().stream()
                .map(entry -> new Yield(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static <T> TreeMap<ResourceId, T> sorted(Map<Identifier, T> byIdentifier) {
        var result = new TreeMap<ResourceId, T>();
        byIdentifier.forEach((id, value) -> result.put(ResourceId.of(id.getNamespace(), id.getPath()), value));
        return result;
    }

    private static <T> Map<Identifier, T> scan(ResourceManager resources, FileToIdConverter lister,
                                                Codec<T> codec) {
        var output = new HashMap<Identifier, T>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, lister, JsonOps.INSTANCE, codec, output);
        return output;
    }
}
