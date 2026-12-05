package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.content.ContentCodecs.BuildingSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.DefenseSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.FoundingSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.JobSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.MaterialCostSpec;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.defense.DefenseSettings;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.JobDefinition;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.economy.Yield;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.rules.Expression;
import com.devscafe.citymustgrow.core.rules.Rule;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import com.devscafe.citymustgrow.core.rules.VillageMetrics;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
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
    public static final FileToIdConverter BUILDINGS = FileToIdConverter.json("citymustgrow/building");
    public static final FileToIdConverter DEFENSE = FileToIdConverter.json("citymustgrow/defense");
    public static final FileToIdConverter NETWORK = FileToIdConverter.json("citymustgrow/network");
    public static final FileToIdConverter FOUNDING = FileToIdConverter.json("citymustgrow/founding");

    private ContentLoader() {
    }

    /**
     * Files that do not parse are logged and skipped by vanilla; rules that parse but read
     * unknown metrics are reported to {@code problems} and skipped too.
     */
    public static WorldContent load(ResourceManager resources, int nutritionPerVillager, Consumer<String> problems) {
        return assemble(new ContentFiles(
                scan(resources, JOBS, ContentCodecs.JOB),
                scan(resources, FOODS, ContentCodecs.FOOD),
                scan(resources, RULES, ContentCodecs.RULE),
                scan(resources, MATERIAL_COSTS, ContentCodecs.MATERIAL_COST),
                scan(resources, BUILDINGS, ContentCodecs.BUILDING),
                scan(resources, DEFENSE, ContentCodecs.DEFENSE),
                scan(resources, NETWORK, ContentCodecs.NETWORK),
                scan(resources, FOUNDING, ContentCodecs.FOUNDING)), nutritionPerVillager, problems);
    }

    static WorldContent assemble(ContentFiles files, int nutritionPerVillager, Consumer<String> problems) {
        var definitions = sorted(files.jobs()).entrySet().stream()
                .map(entry -> new JobDefinition(entry.getKey(), entry.getValue().weight(),
                        yields(entry.getValue().yields()), yields(entry.getValue().finds())))
                .toList();
        var nutrition = new HashMap<ResourceId, Integer>();
        sorted(files.foods()).forEach((id, food) -> nutrition.put(id, food.nutrition()));
        var book = RuleBook.ofValid(sorted(files.rules()).entrySet().stream()
                .map(entry -> new Rule(entry.getKey(), entry.getValue().when(), entry.getValue().actions(),
                        entry.getValue().priority(), entry.getValue().cooldown()))
                .toList(), VillageMetrics::isKnown, problems);
        var defense = sorted(files.defense());
        return new WorldContent(new Economy(definitions, new Diet(nutrition, nutritionPerVillager)), book,
                materialCosts(files.materials()), buildings(files.buildings(), problems),
                defenseSettings(defense), guardRecruitment(defense), networkSettings(files.network()),
                founding(files.founding()));
    }

    /** What a found village starts with: every file merged in id order, a later file's amount for an item wins. */
    private static Map<ResourceId, Long> founding(Map<Identifier, FoundingSpec> files) {
        var stock = new TreeMap<ResourceId, Long>();
        sorted(files).values().forEach(file -> stock.putAll(file.stock()));
        return stock;
    }

    /** No network file: the shipped defaults. The last file wins. */
    private static NetworkSettings networkSettings(Map<Identifier, NetworkSettings> network) {
        var byId = sorted(network);
        return byId.isEmpty() ? NetworkSettings.defaults() : byId.get(byId.lastKey());
    }

    /** No defense file (or an empty data pack): the shipped defaults. The last file wins. */
    private static DefenseSettings defenseSettings(TreeMap<ResourceId, DefenseSpec> defense) {
        if (defense.isEmpty()) {
            return DefenseSettings.defaults();
        }
        var spec = defense.get(defense.lastKey());
        return new DefenseSettings(spec.sightRadius(), spec.relayRadius(), spec.dangerRadius(),
                spec.threatMemoryTicks(), spec.squadThreshold(), spec.musterRadius(), spec.alarmTicks(),
                spec.utilityRange(), spec.watchtowerSightRadius(), spec.reinforceRadius());
    }

    private static GuardRecruitment guardRecruitment(TreeMap<ResourceId, DefenseSpec> defense) {
        if (defense.isEmpty()) {
            return GuardRecruitment.defaults();
        }
        var spec = defense.get(defense.lastKey());
        return new GuardRecruitment(spec.guardCost(), spec.villagersPerGuard(),
                spec.maxGuards(), spec.hireCooldownTicks(), spec.guardPersona());
    }

    /** Building types whose condition reads unknown metrics are reported and skipped, like rules. */
    private static List<BuildingType> buildings(Map<Identifier, BuildingSpec> files, Consumer<String> problems) {
        return sorted(files).entrySet().stream()
                .filter(entry -> knowsAll(entry.getKey(), entry.getValue(), problems))
                .map(entry -> new BuildingType(entry.getKey(), entry.getValue().priority(), entry.getValue().when(),
                        entry.getValue().templates(), entry.getValue().fallback(), entry.getValue().shelter(),
                        entry.getValue().urgency().orElse(new Expression.Number(0)), entry.getValue().blocking()))
                .toList();
    }

    private static boolean knowsAll(ResourceId id, BuildingSpec spec, Consumer<String> problems) {
        var variables = new TreeSet<String>();
        spec.when().collectVariables(variables);
        spec.urgency().ifPresent(urgency -> urgency.collectVariables(variables));
        var unknown = variables.stream().filter(name -> !VillageMetrics.isKnown(name)).toList();
        if (!unknown.isEmpty()) {
            problems.accept("building " + id + " reads unknown metrics " + unknown);
        }
        return unknown.isEmpty();
    }

    /** All cost files merged in id order: a later file overrides an item's cost from an earlier one. */
    private static MaterialCosts materialCosts(Map<Identifier, MaterialCostSpec> files) {
        var costs = new TreeMap<ResourceId, Map<MaterialKey, Double>>();
        sorted(files).values().forEach(file -> costs.putAll(file.costs()));
        return new MaterialCosts(costs);
    }

    private static List<Yield> yields(Map<ResourceId, Double> perWorker) {
        return new TreeMap<>(perWorker).entrySet().stream()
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
