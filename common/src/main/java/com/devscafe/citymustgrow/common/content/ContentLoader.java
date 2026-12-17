package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.content.ContentCodecs.BuildingSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.DefenseSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.FoundingSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.JobSpec;
import com.devscafe.citymustgrow.common.content.ContentCodecs.MaterialCostSpec;
import com.devscafe.citymustgrow.core.app.VillageProgress;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.defense.DefenseSettings;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.JobDefinition;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.economy.Yield;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.rules.Condition;
import com.devscafe.citymustgrow.core.rules.Expression;
import com.devscafe.citymustgrow.core.rules.LevelLadder;
import com.devscafe.citymustgrow.core.rules.LevelRule;
import com.devscafe.citymustgrow.core.rules.Need;
import com.devscafe.citymustgrow.core.rules.Rule;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import com.devscafe.citymustgrow.core.rules.VillageMetrics;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.util.HashMap;
import com.devscafe.citymustgrow.core.craft.Chain;
import com.devscafe.citymustgrow.core.craft.Crafts;
import com.devscafe.citymustgrow.core.network.Windfalls;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;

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
    public static final FileToIdConverter CHAINS = FileToIdConverter.json("citymustgrow/chain");
    public static final FileToIdConverter WINDFALLS = FileToIdConverter.json("citymustgrow/windfall");
    public static final FileToIdConverter LEVELS = FileToIdConverter.json("citymustgrow/level");
    public static final FileToIdConverter NEEDS = FileToIdConverter.json("citymustgrow/need");

    /** Highest data pack file format this version reads; a file may declare its own with a {@code format} field. */
    public static final int FORMAT = 1;

    private ContentLoader() {
    }

    /**
     * Files that do not parse are logged and skipped by vanilla; rules that parse but read
     * unknown metrics are reported to {@code problems} and skipped too.
     */
    public static WorldContent load(ResourceManager resources, int nutritionPerVillager, Consumer<String> problems) {
        return assemble(new ContentFiles(
                scan(resources, JOBS, ContentCodecs.JOB, problems),
                scan(resources, FOODS, ContentCodecs.FOOD, problems),
                scan(resources, RULES, ContentCodecs.RULE, problems),
                scan(resources, MATERIAL_COSTS, ContentCodecs.MATERIAL_COST, problems),
                scan(resources, BUILDINGS, ContentCodecs.BUILDING, problems),
                scan(resources, DEFENSE, ContentCodecs.DEFENSE, problems),
                scan(resources, NETWORK, ContentCodecs.NETWORK, problems),
                scan(resources, FOUNDING, ContentCodecs.FOUNDING, problems),
                scan(resources, CHAINS, ContentCodecs.CHAIN, problems),
                scan(resources, WINDFALLS, ContentCodecs.WINDFALLS, problems),
                scan(resources, LEVELS, ContentCodecs.LEVEL, problems),
                scan(resources, NEEDS, ContentCodecs.NEED, problems)), nutritionPerVillager, problems);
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
        var buildings = buildings(files.buildings(), problems);
        return new WorldContent(new Economy(definitions, new Diet(nutrition, nutritionPerVillager)), book,
                materialCosts(files.materials()), buildings,
                defenseSettings(defense), guardRecruitment(defense), networkSettings(files.network()),
                founding(files.founding()), crafts(files.chains(), problems), windfalls(files.windfalls()),
                levels(files.levels(), problems), needs(files.needs(), buildings, problems));
    }

    /**
     * The needs villages feel, in id order. A need reading unknown metrics is reported and left out,
     * like a rule; an answer naming a building no data pack defines, or a work the mod does not
     * know, is reported and dropped, the rest of the need still loads.
     */
    private static List<Need> needs(Map<Identifier, ContentCodecs.NeedSpec> files, List<BuildingType> buildings,
                                    Consumer<String> problems) {
        var known = buildings.stream().map(BuildingType::id).collect(java.util.stream.Collectors.toCollection(TreeSet::new));
        var needs = new java.util.ArrayList<Need>();
        sorted(files).forEach((id, spec) -> {
            var answers = new java.util.ArrayList<Need.Answer>();
            for (var answer : spec.answers()) {
                var when = answer.when().orElse(Condition.ALWAYS);
                if (answer.work().isPresent()) {
                    if (VillageWork.of(answer.work().get()).isPresent()) {
                        answers.add(new Need.Answer(answer.work().get(), when, true));
                    } else {
                        problems.accept("need " + id + " answers with unknown work " + answer.work().get());
                    }
                } else if (known.contains(answer.building().orElseThrow())) {
                    answers.add(new Need.Answer(answer.building().get(), when));
                } else {
                    problems.accept("need " + id + " answers with unknown building " + answer.building().get());
                }
            }
            var need = new Need(id, spec.pressure(), spec.urgency().orElse(new Expression.Number(0)),
                    spec.when().orElse(Condition.ALWAYS), spec.nextLevel(), answers);
            var unknown = need.variables().stream().filter(name -> !VillageProgress.isKnown(name)).toList();
            if (unknown.isEmpty()) {
                needs.add(need);
            } else {
                problems.accept("need " + id + " reads unknown metrics " + unknown);
            }
        });
        return needs;
    }

    /**
     * The levels villages climb: each file is named after the level it leads to ({@code level/3.json}),
     * and of two packs' files for the same level the later id wins. A file with another name, a level
     * reading unknown metrics and every level above a missing one are reported and left out.
     */
    private static LevelLadder levels(Map<Identifier, ContentCodecs.LevelSpec> files, Consumer<String> problems) {
        var byLevel = new TreeMap<Integer, LevelRule>();
        sorted(files).forEach((id, spec) -> {
            try {
                int level = Integer.parseInt(id.path());
                byLevel.put(level, new LevelRule(level, spec.requires()));
            } catch (IllegalArgumentException bad) {
                problems.accept("level " + id + ": its file must be named after the level it leads to, "
                        + LevelRule.FIRST + " or higher");
            }
        });
        return LevelLadder.ofValid(List.copyOf(byLevel.values()), VillageProgress::isKnown, problems);
    }

    /** A chain that is not valid (bad amounts) is reported and skipped. */
    private static Crafts crafts(Map<Identifier, ContentCodecs.ChainSpec> files, Consumer<String> problems) {
        var chains = new java.util.ArrayList<Chain>();
        sorted(files).forEach((id, spec) -> {
            try {
                chains.add(new Chain(id, spec.job(), spec.minLevel(), new TreeMap<>(spec.inputs()),
                        new TreeMap<>(spec.outputs()), spec.maturityDays(), spec.batchesPerWorker(), spec.workshop()));
            } catch (IllegalArgumentException bad) {
                problems.accept("chain " + id + ": " + bad.getMessage());
            }
        });
        return new Crafts(chains);
    }

    /** Windfall settings of the last file; the entries of every file merged in id order, a later file's lot for a good winning. */
    private static Windfalls windfalls(Map<Identifier, Windfalls> files) {
        var byId = sorted(files);
        if (byId.isEmpty()) {
            return Windfalls.NONE;
        }
        var last = byId.get(byId.lastKey());
        var entries = new TreeMap<ResourceId, Windfalls.Entry>();
        byId.values().forEach(file -> file.entries().forEach(entry -> entries.put(entry.good(), entry)));
        return new Windfalls(List.copyOf(entries.values()), last.baseChancePermille(), last.cooldownDays(),
                last.guaranteeDays(), last.roadBonusPercent(), last.affinityBonusPercent(),
                last.distanceBonusPercentPer100(), last.networkPerWeek(), last.villagePerWeek(), last.stockCap());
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
                spec.utilityRange(), spec.watchtowerSightRadius(), spec.reinforceRadius(), spec.extras().limits(),
                spec.extras().healing());
    }

    private static GuardRecruitment guardRecruitment(TreeMap<ResourceId, DefenseSpec> defense) {
        if (defense.isEmpty()) {
            return GuardRecruitment.defaults();
        }
        var spec = defense.get(defense.lastKey());
        return new GuardRecruitment(spec.guardCost(), spec.maxGuards(), spec.hireCooldownTicks(), spec.guardPersona());
    }

    /**
     * The kinds of building, in id order. One that upgrades to itself or to a building no data pack
     * defines is reported and loads as a building that is never improved.
     */
    private static List<BuildingType> buildings(Map<Identifier, BuildingSpec> files, Consumer<String> problems) {
        var all = sorted(files);
        return all.entrySet().stream()
                .map(entry -> {
                    var spec = entry.getValue();
                    var better = spec.upgradesTo().filter(id -> {
                        boolean known = all.containsKey(id) && !id.equals(entry.getKey());
                        if (!known) {
                            problems.accept("building " + entry.getKey() + " upgrades to " + id
                                    + ", which is no other building; it is never improved");
                        }
                        return known;
                    });
                    var generated = spec.generated().filter(asked -> {
                        boolean made = Structures.generator(asked.type()).isPresent();
                        if (!made) {
                            problems.accept("building " + entry.getKey() + " asks for a generated " + asked.type()
                                    + ", which no generator makes; it is built from its templates");
                        }
                        return made;
                    });
                    return new BuildingType(entry.getKey(), spec.templates(), spec.fallback(), spec.shelter(), spec.blocking(),
                            spec.requiresCartographerLevel(), spec.placement(), spec.level(), better, generated);
                })
                .toList();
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

    /**
     * Reads every file of a folder. A file that is not JSON, does not match its schema (the reason
     * names the field), or declares a {@code format} newer than {@link #FORMAT} is reported with its
     * path and left out; the other files still load.
     */
    public static <T> Map<Identifier, T> scan(ResourceManager resources, FileToIdConverter lister, Codec<T> codec,
                                                Consumer<String> problems) {
        var output = new HashMap<Identifier, T>();
        lister.listMatchingResources(resources).forEach((file, resource) -> {
            var id = lister.fileToId(file);
            try (var reader = resource.openAsReader()) {
                var json = GsonHelper.parse(reader);
                var format = declaredFormat(json);
                if (format > FORMAT) {
                    problems.accept("data pack file " + file + " (from " + resource.sourcePackId() + "): format "
                            + format + " is newer than the supported " + FORMAT);
                    return;
                }
                codec.parse(JsonOps.INSTANCE, json).ifSuccess(value -> output.put(id, value))
                        .ifError(error -> problems.accept("data pack file " + file + " (from "
                                + resource.sourcePackId() + "): " + error.message()));
            } catch (IOException | JsonParseException exception) {
                problems.accept("data pack file " + file + " (from " + resource.sourcePackId() + "): "
                        + exception.getMessage());
            }
        });
        return output;
    }

    /** The file's {@code format} number, 1 when it declares none (or not a whole number). */
    static int declaredFormat(JsonElement json) {
        if (json.isJsonObject() && json.getAsJsonObject().get("format") instanceof JsonPrimitive primitive
                && primitive.isNumber()) {
            return primitive.getAsInt();
        }
        return FORMAT;
    }
}
