package com.devscafe.citymustgrow.common.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.rules.AdjustJobWeight;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

class ContentCodecsTest {

    private static JsonElement json(String text) {
        return GsonHelper.parse(text);
    }

    @Test
    void parses_a_rule_with_defaults() {
        var spec = ContentCodecs.RULE.parse(JsonOps.INSTANCE, json("""
                {"when": "food_days < 2", "do": [
                  {"type": "citymustgrow:adjust_job_weight", "job": "minecraft:farmer", "factor": 3, "days": 2}]}
                """)).getOrThrow();

        assertThat(spec.priority()).isZero();
        assertThat(spec.cooldown()).isZero();
        assertThat(spec.actions()).containsExactly(new AdjustJobWeight(ResourceId.parse("farmer"), 3, 2));
    }

    @Test
    void syntax_errors_in_conditions_are_data_errors_with_the_column() {
        var result = ContentCodecs.RULE.parse(JsonOps.INSTANCE, json("""
                {"when": "food_days <", "do": []}
                """));

        assertThat(result.error()).hasValueSatisfying(error -> assertThat(error.message()).contains("column"));
    }

    @Test
    void unknown_action_types_are_rejected() {
        var result = ContentCodecs.RULE.parse(JsonOps.INSTANCE, json("""
                {"when": "population > 1", "do": [{"type": "citymustgrow:summon_dragon"}]}
                """));

        assertThat(result.error()).hasValueSatisfying(error -> assertThat(error.message()).contains("summon_dragon"));
    }

    @Test
    void rules_from_a_newer_format_are_rejected_instead_of_misread() {
        var result = ContentCodecs.RULE.parse(JsonOps.INSTANCE, json("""
                {"format": 99, "when": "population > 1", "do": []}
                """));

        assertThat(result.error()).isPresent();
    }

    @Test
    void negative_weights_and_zero_nutrition_are_rejected() {
        assertThat(ContentCodecs.JOB.parse(JsonOps.INSTANCE, json("{\"weight\": -1}")).error()).isPresent();
        assertThat(ContentCodecs.FOOD.parse(JsonOps.INSTANCE, json("{\"nutrition\": 0}")).error()).isPresent();
    }

    @Test
    void rules_reading_unknown_metrics_are_reported_and_skipped() {
        var bad = ContentCodecs.RULE.parse(JsonOps.INSTANCE, json("""
                {"when": "mood < 2", "do": []}
                """)).getOrThrow();
        var problems = new ArrayList<String>();

        var content = ContentLoader.assemble(Map.of(), Map.of(),
                Map.of(Identifier.fromNamespaceAndPath("pack", "moody"), bad), Map.of(), 2, problems::add);

        assertThat(content.rules().rules()).isEmpty();
        assertThat(problems).singleElement().asString().contains("pack:moody").contains("mood");
    }

    @Test
    void material_costs_take_item_and_tag_keys_and_later_files_override_earlier_ones() {
        var base = ContentCodecs.MATERIAL_COST.parse(JsonOps.INSTANCE, json("""
                {"costs": {"minecraft:oak_planks": {"#minecraft:logs": 0.25}, "minecraft:cobblestone": {"minecraft:cobblestone": 1}}}
                """)).getOrThrow();
        var override = ContentCodecs.MATERIAL_COST.parse(JsonOps.INSTANCE, json("""
                {"costs": {"minecraft:cobblestone": {"minecraft:cobblestone": 2}}}
                """)).getOrThrow();

        var content = ContentLoader.assemble(Map.of(), Map.of(), Map.of(),
                Map.of(Identifier.fromNamespaceAndPath("a", "base"), base, Identifier.fromNamespaceAndPath("b", "override"), override),
                2, problem -> { });

        var costs = content.materials().costOf(Map.of(ResourceId.parse("oak_planks"), 8L, ResourceId.parse("cobblestone"), 3L));
        assertThat(costs).containsEntry(MaterialKey.parse("#minecraft:logs"), 2L)
                .containsEntry(MaterialKey.parse("minecraft:cobblestone"), 6L);
    }
}
