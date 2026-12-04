package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.rules.AdjustJobWeight;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.rules.Condition;
import com.devscafe.citymustgrow.core.rules.RuleAction;
import com.devscafe.citymustgrow.core.rules.RuleParser;
import com.devscafe.citymustgrow.core.rules.RuleSyntaxException;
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

    /** {@code {"weight": 0.5, "yields": {"minecraft:bread": 1.0}}} */
    public record JobSpec(double weight, Map<ResourceId, Double> yields) {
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
     * {@code {"priority": 10, "when": "free_homes < 2", "templates": {"plains": [...]}, "default": [...]}}:
     * a kind of building, when a village needs it and the structure templates it may use.
     */
    public record BuildingSpec(int priority, Condition when, Map<Landscape, List<ResourceId>> templates,
                               List<ResourceId> fallback) {
    }

    /** A rule action type: its {@code "type"} id, class and JSON codec. */
    public record ActionType<A extends RuleAction>(Identifier id, Class<A> type, MapCodec<A> codec) {
    }

    public static final Codec<JobSpec> JOB = RecordCodecBuilder.create(instance -> instance.group(
            Codec.doubleRange(0, Double.MAX_VALUE).fieldOf("weight").forGetter(JobSpec::weight),
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID, Codec.doubleRange(0, Double.MAX_VALUE))
                    .optionalFieldOf("yields", Map.of()).forGetter(JobSpec::yields)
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

    private static final Codec<Landscape> LANDSCAPE = Codec.STRING.comapFlatMap(raw -> {
        try {
            return DataResult.success(Landscape.valueOf(raw.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "unknown landscape " + raw);
        }
    }, landscape -> landscape.name().toLowerCase(Locale.ROOT));

    private static final Codec<Condition> CONDITION = Codec.STRING.flatXmap(ContentCodecs::parseCondition,
            condition -> DataResult.error(() -> "conditions are read-only"));

    public static final Codec<BuildingSpec> BUILDING = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("priority", 0).forGetter(BuildingSpec::priority),
            CONDITION.fieldOf("when").forGetter(BuildingSpec::when),
            Codec.unboundedMap(LANDSCAPE, VillageCodecs.RESOURCE_ID.listOf())
                    .optionalFieldOf("templates", Map.of()).forGetter(BuildingSpec::templates),
            VillageCodecs.RESOURCE_ID.listOf().optionalFieldOf("default", List.of()).forGetter(BuildingSpec::fallback)
    ).apply(instance, BuildingSpec::new));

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
