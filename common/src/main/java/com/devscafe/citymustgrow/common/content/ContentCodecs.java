package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.defense.DefenseSettings;
import com.devscafe.citymustgrow.core.village.Placement;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.defense.Healing;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.network.Windfalls;
import com.devscafe.citymustgrow.core.rules.AdjustJobWeight;
import com.devscafe.citymustgrow.core.rules.Condition;
import com.devscafe.citymustgrow.core.rules.Expression;
import com.devscafe.citymustgrow.core.rules.LevelRule;
import com.devscafe.citymustgrow.core.rules.RuleAction;
import com.devscafe.citymustgrow.core.rules.RuleParser;
import com.devscafe.citymustgrow.core.rules.RuleSyntaxException;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

/**
 * JSON formats of the data pack content ({@code data/<ns>/citymustgrow/{job,food,rule,material_cost,building}/*.json}).
 * Ids come from the file path, so the formats never repeat them.
 */
public final class ContentCodecs {

    /** Current rule file format; files declaring a newer one are rejected, not misread. */
    public static final int RULE_FORMAT = 1;

    /** {@code {"weight": 0.5, "yields": {"minecraft:bread": 1.0}, "finds": {"minecraft:emerald": 0.15}}} */
    public record JobSpec(double weight, Map<ResourceId, Double> yields, Map<ResourceId, Double> finds) {
    }

    /** {@code {"nutrition": 4}} */
    public record FoodSpec(int nutrition) {
    }

    /** {@code {"when": "food_days < 2", "priority": 10, "cooldown": 1, "do": [...]}} */
    public record RuleSpec(int format, Condition when, int priority, int cooldown, List<RuleAction> actions) {
    }

    /** {@code {"costs": {"minecraft:oak_planks": {"#minecraft:logs": 0.25}}}} */
    public record MaterialCostSpec(Map<ResourceId, Map<MaterialKey, Double>> costs) {
    }

    /**
     * {@code {"templates": {"plains": [...]}, "default": [...]}}: a kind of building and the structure
     * templates it may use; {@code "shelter": true} for the ones villagers hide in once built;
     * {@code "level": 3} for the ones only a village of that level or higher raises;
     * {@code "upgrades_to": "citymustgrow:improved_house"} for the ones improved where they stand
     * into another kind (which is then never raised on new land);
     * {@code "generated": {"type": "house", "floors": 1, "beds": 1, "min_size": 5, "max_size": 9}}
     * for the ones the structure generator draws for each village (their templates are then only
     * what it falls back to). When a village
     * wants one is said by the need it answers ({@link NeedSpec}).
     */
    public record BuildingSpec(Map<Landscape, List<ResourceId>> templates, List<ResourceId> fallback, boolean shelter,
                               boolean blocking, int requiresCartographerLevel, Placement placement, int level,
                               Optional<ResourceId> upgradesTo, Optional<BuildingType.Generated> generated) {
    }

    /**
     * {@code {"pressure": 40, "urgency": "25 - food_days * 5", "when": "food_days < 3",
     * "answers": [{"building": "citymustgrow:farm"}]}}: something a village may be short of, how hard
     * it presses and what answers it, in order ({@link com.devscafe.citymustgrow.core.rules.Need}).
     */
    public record NeedSpec(double pressure, Optional<Expression> urgency, Optional<Condition> when, boolean nextLevel,
                           List<AnswerSpec> answers) {
    }

    /**
     * {@code {"building": "citymustgrow:well", "when": "buildings.citymustgrow:well < 1"}}, or
     * {@code {"work": "citymustgrow:lamps", "when": "dark_spots > 0"}} for a work that is no building
     * ({@link com.devscafe.citymustgrow.core.rules.VillageWork}): one answer of a need. Exactly one of the two.
     */
    public record AnswerSpec(Optional<ResourceId> building, Optional<ResourceId> work, Optional<Condition> when) {
    }

    /**
     * {@code {"requires": ["population >= 8", "built.citymustgrow:storehouse >= 1"]}}: everything a
     * village must show to reach the level its file is named after ({@code level/3.json}).
     */
    public record LevelSpec(List<LevelRule.Requirement> requires) {
    }

    /**
     * Tuning of the Utility AI and guard recruitment, every field optional with the shipped
     * defaults: {@code {"sight_radius": 16, "danger_radius": 8, "guard_cost": [{"item": "iron_ingot",
     * "amount": 12}, {"item": "emerald", "amount": 6}], ...}} (the first price the stock affords pays). See {@link com.devscafe.citymustgrow.core.defense.DefenseSettings}
     * and {@link com.devscafe.citymustgrow.core.defense.GuardRecruitment} for what each means.
     */
    public record DefenseSpec(int sightRadius, int relayRadius, int dangerRadius, long threatMemoryTicks,
                              int squadThreshold, int musterRadius, long alarmTicks, int utilityRange,
                              List<GuardRecruitment.Price> guardCost, int maxGuards,
                              long hireCooldownTicks, int watchtowerSightRadius, ResourceId guardPersona,
                              int reinforceRadius, DefenseExtras extras) {
    }

    /** The defense file's optional objects: its {@code limits} and the cleric's {@code healing}. */
    public record DefenseExtras(DefenseSettings.Limits limits, Healing healing) {
        public static final DefenseExtras DEFAULT = new DefenseExtras(DefenseSettings.Limits.DEFAULT, Healing.defaults());
    }

    /** A rule action type: its {@code "type"} id, class and JSON codec. */
    public record ActionType<A extends RuleAction>(Identifier id, Class<A> type, MapCodec<A> codec) {
    }

    public static final Codec<JobSpec> JOB = RecordCodecBuilder.create(instance -> instance.group(
            Codec.doubleRange(0, Double.MAX_VALUE).fieldOf("weight").forGetter(JobSpec::weight),
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID, Codec.doubleRange(0, Double.MAX_VALUE))
                    .optionalFieldOf("yields", Map.of()).forGetter(JobSpec::yields),
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID, Codec.doubleRange(0, Double.MAX_VALUE))
                    .optionalFieldOf("finds", Map.of()).forGetter(JobSpec::finds)
    ).apply(instance, JobSpec::new));

    public static final Codec<FoodSpec> FOOD = RecordCodecBuilder.create(instance -> instance.group(
            ExtraCodecs.POSITIVE_INT.fieldOf("nutrition").forGetter(FoodSpec::nutrition)
    ).apply(instance, FoodSpec::new));

    private static final Codec<MaterialKey> MATERIAL_KEY = Codec.STRING.comapFlatMap(raw -> {
        try {
            return DataResult.success(MaterialKey.parse(raw));
        } catch (IllegalArgumentException e) {
            return DataResult.error(e::getMessage);
        }
    }, MaterialKey::toString);

    public static final Codec<MaterialCostSpec> MATERIAL_COST = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID,
                    Codec.unboundedMap(MATERIAL_KEY, Codec.doubleRange(0, Double.MAX_VALUE)))
                    .fieldOf("costs").forGetter(MaterialCostSpec::costs)
    ).apply(instance, MaterialCostSpec::new));

    public static final Codec<Landscape> LANDSCAPE = Codec.STRING.comapFlatMap(raw -> {
        try {
            return DataResult.success(Landscape.valueOf(raw.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "unknown landscape " + raw);
        }
    }, landscape -> landscape.name().toLowerCase(Locale.ROOT));

    private static final Codec<Condition> CONDITION = Codec.STRING.flatXmap(ContentCodecs::parseCondition,
            condition -> DataResult.error(() -> "conditions are read-only"));

    private static final Codec<Expression> EXPRESSION = Codec.STRING.flatXmap(ContentCodecs::parseExpression,
            expression -> DataResult.error(() -> "expressions are read-only"));

    /** {@code "center"}, {@code "water"} or {@code "edge"} (RP.5). */
    private static final Codec<Placement> PLACEMENT = Codec.STRING.comapFlatMap(raw -> {
        try {
            return DataResult.success(Placement.valueOf(raw.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "unknown placement " + raw + " (center, water or edge)");
        }
    }, placement -> placement.name().toLowerCase(Locale.ROOT));


    /**
     * A generated building's fields as written: {@code min_size}/{@code max_size} hold for both
     * sides, {@code min_width}/{@code max_width}/{@code min_depth}/{@code max_depth} for one side and
     * win over them; every side must end up with both bounds.
     */
    private record GeneratedFields(String type, int floors, int beds, Optional<Integer> minSize, Optional<Integer> maxSize,
                                   Optional<Integer> minWidth, Optional<Integer> maxWidth, Optional<Integer> minDepth,
                                   Optional<Integer> maxDepth) {

        DataResult<BuildingType.Generated> generated() {
            var widths = side("width", minWidth.or(() -> minSize), maxWidth.or(() -> maxSize));
            var depths = side("depth", minDepth.or(() -> minSize), maxDepth.or(() -> maxSize));
            return widths.apply2((wide, deep) -> new BuildingType.Generated(type, floors, beds, wide[0], wide[1], deep[0],
                    deep[1]), depths);
        }

        private static DataResult<int[]> side(String name, Optional<Integer> min, Optional<Integer> max) {
            if (min.isEmpty() || max.isEmpty()) {
                return DataResult.error(() -> "no " + (min.isEmpty() ? "min" : "max") + "_" + name + " (nor "
                        + (min.isEmpty() ? "min" : "max") + "_size)");
            }
            return max.get() < min.get()
                    ? DataResult.error(() -> "the largest " + name + " " + max.get() + " is below the smallest " + min.get())
                    : DataResult.success(new int[] {min.get(), max.get()});
        }

        static GeneratedFields of(BuildingType.Generated asked) {
            boolean square = asked.minWidth() == asked.minDepth() && asked.maxWidth() == asked.maxDepth();
            return square
                    ? new GeneratedFields(asked.type(), asked.floors(), asked.beds(), Optional.of(asked.minWidth()),
                            Optional.of(asked.maxWidth()), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty())
                    : new GeneratedFields(asked.type(), asked.floors(), asked.beds(), Optional.empty(), Optional.empty(),
                            Optional.of(asked.minWidth()), Optional.of(asked.maxWidth()), Optional.of(asked.minDepth()),
                            Optional.of(asked.maxDepth()));
        }
    }

    private static final Codec<BuildingType.Generated> GENERATED = RecordCodecBuilder.<GeneratedFields>create(
            instance -> instance.group(
                    Codec.STRING.fieldOf("type").forGetter(GeneratedFields::type),
                    Codec.intRange(1, 9).optionalFieldOf("floors", 1).forGetter(GeneratedFields::floors),
                    Codec.intRange(0, 99).optionalFieldOf("beds", 0).forGetter(GeneratedFields::beds),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("min_size").forGetter(GeneratedFields::minSize),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("max_size").forGetter(GeneratedFields::maxSize),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("min_width").forGetter(GeneratedFields::minWidth),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("max_width").forGetter(GeneratedFields::maxWidth),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("min_depth").forGetter(GeneratedFields::minDepth),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("max_depth").forGetter(GeneratedFields::maxDepth)
            ).apply(instance, GeneratedFields::new)).comapFlatMap(GeneratedFields::generated, GeneratedFields::of);

    public static final Codec<BuildingSpec> BUILDING = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(LANDSCAPE, VillageCodecs.RESOURCE_ID.listOf())
                    .optionalFieldOf("templates", Map.of()).forGetter(BuildingSpec::templates),
            VillageCodecs.RESOURCE_ID.listOf().optionalFieldOf("default", List.of()).forGetter(BuildingSpec::fallback),
            Codec.BOOL.optionalFieldOf("shelter", false).forGetter(BuildingSpec::shelter),
            Codec.BOOL.optionalFieldOf("blocking", false).forGetter(BuildingSpec::blocking),
            Codec.intRange(0, 5).optionalFieldOf("requires_cartographer_level", 0)
                    .forGetter(BuildingSpec::requiresCartographerLevel),
            PLACEMENT.optionalFieldOf("placement", Placement.CENTER).forGetter(BuildingSpec::placement),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("level", 1).forGetter(BuildingSpec::level),
            VillageCodecs.RESOURCE_ID.optionalFieldOf("upgrades_to").forGetter(BuildingSpec::upgradesTo),
            GENERATED.optionalFieldOf("generated").forGetter(BuildingSpec::generated)
    ).apply(instance, BuildingSpec::new));

    private static final Codec<AnswerSpec> ANSWER = RecordCodecBuilder.<AnswerSpec>create(instance -> instance.group(
            VillageCodecs.RESOURCE_ID.optionalFieldOf("building").forGetter(AnswerSpec::building),
            VillageCodecs.RESOURCE_ID.optionalFieldOf("work").forGetter(AnswerSpec::work),
            CONDITION.optionalFieldOf("when").forGetter(AnswerSpec::when)
    ).apply(instance, AnswerSpec::new)).validate(answer -> answer.building().isPresent() != answer.work().isPresent()
            ? DataResult.success(answer)
            : DataResult.error(() -> "an answer is a building or a work, one of the two"));

    public static final Codec<NeedSpec> NEED = RecordCodecBuilder.create(instance -> instance.group(
            Codec.doubleRange(0, 100).fieldOf("pressure").forGetter(NeedSpec::pressure),
            EXPRESSION.optionalFieldOf("urgency").forGetter(NeedSpec::urgency),
            CONDITION.optionalFieldOf("when").forGetter(NeedSpec::when),
            Codec.BOOL.optionalFieldOf("next_level", false).forGetter(NeedSpec::nextLevel),
            ANSWER.listOf().optionalFieldOf("answers", List.of()).forGetter(NeedSpec::answers)
    ).apply(instance, NeedSpec::new));

    private static final Codec<LevelRule.Requirement> REQUIREMENT = Codec.STRING.comapFlatMap(
            raw -> parseCondition(raw).map(condition -> new LevelRule.Requirement(raw, condition)),
            LevelRule.Requirement::text);

    public static final Codec<LevelSpec> LEVEL = REQUIREMENT.listOf().fieldOf("requires").codec()
            .xmap(LevelSpec::new, LevelSpec::requires);

    /**
     * Tuning of the village network ({@code citymustgrow/network/*.json}), every field optional with
     * the shipped defaults; see {@link NetworkSettings} for what each means. Inconsistent values (asking
     * for more than is kept) are rejected and the file skipped.
     */
    public static final Codec<NetworkSettings> NETWORK = RecordCodecBuilder.create(instance -> {
        var defaults = NetworkSettings.defaults();
        return instance.group(
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("neighbour_radius", defaults.neighbourRadius())
                        .forGetter(NetworkSettings::neighbourRadius),
                ExtraCodecs.POSITIVE_INT.optionalFieldOf("blocks_per_day", defaults.blocksPerDay())
                        .forGetter(NetworkSettings::blocksPerDay),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("food_keep_days", defaults.foodKeepDays())
                        .forGetter(NetworkSettings::foodKeepDays),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("food_want_days", defaults.foodWantDays())
                        .forGetter(NetworkSettings::foodWantDays),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("material_keep", defaults.materialKeep())
                        .forGetter(NetworkSettings::materialKeep),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("material_want", defaults.materialWant())
                        .forGetter(NetworkSettings::materialWant),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("base_capacity", defaults.baseCapacity())
                        .forGetter(NetworkSettings::baseCapacity),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("capacity_per_affinity", defaults.capacityPerAffinity())
                        .forGetter(NetworkSettings::capacityPerAffinity),
                ExtraCodecs.POSITIVE_INT.optionalFieldOf("max_affinity", defaults.maxAffinity())
                        .forGetter(NetworkSettings::maxAffinity),
                ExtraCodecs.POSITIVE_INT.optionalFieldOf("max_catch_up_days", defaults.maxCatchUpDays())
                        .forGetter(NetworkSettings::maxCatchUpDays),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("plaza_clearance", defaults.plazaClearance())
                        .forGetter(NetworkSettings::plazaClearance),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("road_affinity", defaults.roadAffinity())
                        .forGetter(NetworkSettings::roadAffinity),
                ExtraCodecs.POSITIVE_INT.optionalFieldOf("affinity_decay_days", defaults.affinityDecayDays())
                        .forGetter(NetworkSettings::affinityDecayDays),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("caravan_loss_affinity", defaults.caravanLossAffinity())
                        .forGetter(NetworkSettings::caravanLossAffinity),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("mutual_defense_affinity", defaults.mutualDefenseAffinity())
                        .forGetter(NetworkSettings::mutualDefenseAffinity),
                Codec.intRange(0, 10_000).optionalFieldOf("allied_standing_basis_points", defaults.alliedStandingBasisPoints())
                        .forGetter(NetworkSettings::alliedStandingBasisPoints)
        ).apply(instance, NetworkSettings::new);
    });

    /** {@code {"item": "minecraft:iron_ingot", "amount": 12}}: one way to pay for a guard. */
    private static final Codec<GuardRecruitment.Price> GUARD_PRICE = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.RESOURCE_ID.fieldOf("item").forGetter(GuardRecruitment.Price::item),
            ExtraCodecs.POSITIVE_LONG.fieldOf("amount").forGetter(GuardRecruitment.Price::amount)
    ).apply(instance, GuardRecruitment.Price::new));

    /** {@code {"stock": {"minecraft:oak_log": 24}}}: what a village found in the world brings with it. */
    public record FoundingSpec(Map<ResourceId, Long> stock) {
    }

    public static final Codec<FoundingSpec> FOUNDING = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID, Codec.LONG.validate(amount -> amount >= 0
                            ? DataResult.success(amount) : DataResult.error(() -> "negative stock: " + amount)))
                    .fieldOf("stock").forGetter(FoundingSpec::stock)
    ).apply(instance, FoundingSpec::new));

    /** One production chain's file (R1.32); the file's name is the chain's id. */
    public record ChainSpec(ResourceId job, int minLevel, Map<ResourceId, Long> inputs, Map<ResourceId, Long> outputs,
                            int maturityDays, int batchesPerWorker, Optional<ResourceId> workshop) {

        public ChainSpec(ResourceId job, int minLevel, Map<ResourceId, Long> inputs, Map<ResourceId, Long> outputs,
                         int maturityDays, int batchesPerWorker) {
            this(job, minLevel, inputs, outputs, maturityDays, batchesPerWorker, Optional.empty());
        }
    }

    private static final Codec<Map<ResourceId, Long>> POSITIVE_GOODS = Codec.unboundedMap(VillageCodecs.RESOURCE_ID,
            ExtraCodecs.POSITIVE_LONG);

    public static final Codec<ChainSpec> CHAIN = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.RESOURCE_ID.fieldOf("job").forGetter(ChainSpec::job),
            Codec.intRange(1, 5).optionalFieldOf("min_level", 1).forGetter(ChainSpec::minLevel),
            POSITIVE_GOODS.fieldOf("inputs").forGetter(ChainSpec::inputs),
            POSITIVE_GOODS.fieldOf("outputs").forGetter(ChainSpec::outputs),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("maturity_days", 2).forGetter(ChainSpec::maturityDays),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("batches_per_worker", 1).forGetter(ChainSpec::batchesPerWorker),
            VillageCodecs.RESOURCE_ID.optionalFieldOf("workshop").forGetter(ChainSpec::workshop)
    ).apply(instance, ChainSpec::new));

    /** Turns the constructor checks of a record (an {@code IllegalArgumentException}) into a data error. */
    public static <T> Codec<T> guarded(Codec<T> codec) {
        return new Codec<>() {
            @Override
            public <O> DataResult<com.mojang.datafixers.util.Pair<T, O>> decode(com.mojang.serialization.DynamicOps<O> ops, O input) {
                try {
                    return codec.decode(ops, input);
                } catch (IllegalArgumentException bad) {
                    return DataResult.error(bad::getMessage);
                }
            }

            @Override
            public <O> DataResult<O> encode(T input, com.mojang.serialization.DynamicOps<O> ops, O prefix) {
                return codec.encode(input, ops, prefix);
            }
        };
    }

    private static final Codec<Windfalls.Entry> WINDFALL_ENTRY = guarded(RecordCodecBuilder.<Windfalls.Entry>create(instance -> instance.group(
            VillageCodecs.RESOURCE_ID.fieldOf("item").forGetter(Windfalls.Entry::good),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("weight", 1).forGetter(Windfalls.Entry::weight),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("min", 1).forGetter(Windfalls.Entry::min),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("max", 1).forGetter(Windfalls.Entry::max)
    ).apply(instance, Windfalls.Entry::new)));

    /** Caravan windfalls (R1.27-R1.29), every number optional with the shipped default. */
    public static final Codec<Windfalls> WINDFALLS = guarded(RecordCodecBuilder.<Windfalls>create(instance -> {
        var d = Windfalls.NONE;
        return instance.group(
                WINDFALL_ENTRY.listOf().optionalFieldOf("entries", List.of()).forGetter(Windfalls::entries),
                Codec.intRange(0, 1000).optionalFieldOf("base_chance_permille", d.baseChancePermille())
                        .forGetter(Windfalls::baseChancePermille),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("cooldown_days", d.cooldownDays()).forGetter(Windfalls::cooldownDays),
                ExtraCodecs.POSITIVE_INT.optionalFieldOf("guarantee_days", d.guaranteeDays()).forGetter(Windfalls::guaranteeDays),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("road_bonus_percent", d.roadBonusPercent())
                        .forGetter(Windfalls::roadBonusPercent),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("affinity_bonus_percent", d.affinityBonusPercent())
                        .forGetter(Windfalls::affinityBonusPercent),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("distance_bonus_percent_per_100", d.distanceBonusPercentPer100())
                        .forGetter(Windfalls::distanceBonusPercentPer100),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("network_per_week", d.networkPerWeek()).forGetter(Windfalls::networkPerWeek),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("village_per_week", d.villagePerWeek()).forGetter(Windfalls::villagePerWeek),
                ExtraCodecs.NON_NEGATIVE_LONG.optionalFieldOf("stock_cap", d.stockCap()).forGetter(Windfalls::stockCap)
        ).apply(instance, Windfalls::new);
    }));

    private static final Codec<DefenseSettings.Limits> DEFENSE_LIMITS = RecordCodecBuilder.create(instance -> instance.group(
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("leash_radius", DefenseSettings.Limits.DEFAULT.leashRadius())
                    .forGetter(DefenseSettings.Limits::leashRadius),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("max_hostiles", DefenseSettings.Limits.DEFAULT.maxHostiles())
                    .forGetter(DefenseSettings.Limits::maxHostiles),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("max_relay_hops", DefenseSettings.Limits.DEFAULT.maxRelayHops())
                    .forGetter(DefenseSettings.Limits::maxRelayHops)
    ).apply(instance, DefenseSettings.Limits::new));

    private static final Codec<Healing.Cost> HEALING_COST = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.RESOURCE_ID.fieldOf("item").forGetter(Healing.Cost::item),
            ExtraCodecs.POSITIVE_LONG.fieldOf("amount").forGetter(Healing.Cost::amount)
    ).apply(instance, Healing.Cost::new));

    private static final Codec<Healing> HEALING = RecordCodecBuilder.<Healing>create(instance -> instance.group(
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("range", Healing.defaults().range()).forGetter(Healing::range),
            ExtraCodecs.NON_NEGATIVE_LONG.optionalFieldOf("cooldown_ticks", Healing.defaults().cooldownTicks())
                    .forGetter(Healing::cooldownTicks),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("safe_radius", Healing.defaults().safeRadius())
                    .forGetter(Healing::safeRadius),
            Codec.intRange(1, 100).optionalFieldOf("below_percent", Healing.defaults().below()).forGetter(Healing::below),
            HEALING_COST.listOf().optionalFieldOf("cost", Healing.defaults().cost()).forGetter(Healing::cost)
    ).apply(instance, Healing::new));

    private static final MapCodec<DefenseExtras> DEFENSE_EXTRAS = RecordCodecBuilder.mapCodec(instance -> instance.group(
            DEFENSE_LIMITS.optionalFieldOf("limits", DefenseSettings.Limits.DEFAULT).forGetter(DefenseExtras::limits),
            HEALING.optionalFieldOf("healing", Healing.defaults()).forGetter(DefenseExtras::healing)
    ).apply(instance, DefenseExtras::new));

    public static final Codec<DefenseSpec> DEFENSE = RecordCodecBuilder.create(instance -> instance.group(
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("sight_radius", 16).forGetter(DefenseSpec::sightRadius),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("relay_radius", 12).forGetter(DefenseSpec::relayRadius),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("danger_radius", 8).forGetter(DefenseSpec::dangerRadius),
            ExtraCodecs.POSITIVE_LONG.optionalFieldOf("threat_memory_ticks", 200L).forGetter(DefenseSpec::threatMemoryTicks),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("squad_threshold", 2).forGetter(DefenseSpec::squadThreshold),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("muster_radius", 5).forGetter(DefenseSpec::musterRadius),
            ExtraCodecs.POSITIVE_LONG.optionalFieldOf("alarm_ticks", 600L).forGetter(DefenseSpec::alarmTicks),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("utility_range", 64).forGetter(DefenseSpec::utilityRange),
            GUARD_PRICE.listOf(1, Integer.MAX_VALUE).optionalFieldOf("guard_cost", GuardRecruitment.defaults().prices())
                    .forGetter(DefenseSpec::guardCost),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("max_guards", GuardRecruitment.MAX_GUARDS).forGetter(DefenseSpec::maxGuards),
            ExtraCodecs.POSITIVE_LONG.optionalFieldOf("hire_cooldown_ticks", 24_000L).forGetter(DefenseSpec::hireCooldownTicks),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("watchtower_sight_radius", 40).forGetter(DefenseSpec::watchtowerSightRadius),
            VillageCodecs.RESOURCE_ID.optionalFieldOf("guard_persona", GuardRecruitment.GUARD_PERSONA)
                    .forGetter(DefenseSpec::guardPersona),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("reinforce_radius", 160).forGetter(DefenseSpec::reinforceRadius),
            DEFENSE_EXTRAS.forGetter(DefenseSpec::extras)
    ).apply(instance, DefenseSpec::new));

    private static final MapCodec<AdjustJobWeight> ADJUST_JOB_WEIGHT = RecordCodecBuilder.mapCodec(instance -> instance.group(
            VillageCodecs.RESOURCE_ID.fieldOf("job").forGetter(AdjustJobWeight::job),
            Codec.doubleRange(0, Double.MAX_VALUE).fieldOf("factor").forGetter(AdjustJobWeight::factor),
            ExtraCodecs.POSITIVE_INT.fieldOf("days").forGetter(AdjustJobWeight::days)
    ).apply(instance, AdjustJobWeight::new));

    /** Built-in action types. New ones are added here (and, later, through the public API). */
    public static final List<ActionType<?>> ACTION_TYPES = List.of(
            new ActionType<>(Identifier.fromNamespaceAndPath("citymustgrow", "adjust_job_weight"),
                    AdjustJobWeight.class, ADJUST_JOB_WEIGHT));

    public static final Codec<RuleAction> ACTION = Identifier.CODEC.partialDispatch("type",
            ContentCodecs::typeOf, ContentCodecs::codecOf);

    public static final Codec<RuleSpec> RULE = RecordCodecBuilder.<RuleSpec>create(instance -> instance.group(
            Codec.INT.optionalFieldOf("format", RULE_FORMAT).forGetter(RuleSpec::format),
            CONDITION.fieldOf("when").forGetter(RuleSpec::when),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(RuleSpec::priority),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("cooldown", 0).forGetter(RuleSpec::cooldown),
            ACTION.listOf().fieldOf("do").forGetter(RuleSpec::actions)
    ).apply(instance, RuleSpec::new)).validate(ContentCodecs::checkFormat);

    private ContentCodecs() {
    }

    private static DataResult<Expression> parseExpression(String source) {
        try {
            return DataResult.success(RuleParser.expression(source));
        } catch (RuleSyntaxException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static DataResult<Condition> parseCondition(String source) {
        try {
            return DataResult.success(RuleParser.condition(source));
        } catch (RuleSyntaxException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static DataResult<RuleSpec> checkFormat(RuleSpec spec) {
        return spec.format() <= RULE_FORMAT
                ? DataResult.success(spec)
                : DataResult.error(() -> "rule format " + spec.format() + " is newer than supported " + RULE_FORMAT);
    }

    private static DataResult<Identifier> typeOf(RuleAction action) {
        return ACTION_TYPES.stream().filter(type -> type.type().isInstance(action)).findFirst()
                .map(type -> DataResult.success(type.id()))
                .orElseGet(() -> DataResult.error(() -> "no action type for " + action.getClass().getName()));
    }

    private static DataResult<MapCodec<? extends RuleAction>> codecOf(Identifier id) {
        Optional<MapCodec<? extends RuleAction>> codec = ACTION_TYPES.stream()
                .filter(type -> type.id().equals(id)).findFirst().map(ActionType::codec);
        return codec.<DataResult<MapCodec<? extends RuleAction>>>map(DataResult::success)
                .orElseGet(() -> DataResult.error(() -> "unknown action type " + id));
    }
}
