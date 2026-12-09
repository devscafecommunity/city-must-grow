package com.devscafe.citymustgrow.common.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.DefenseSettings;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.rules.AdjustJobWeight;
import com.devscafe.citymustgrow.core.village.Landscape;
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

        var content = ContentLoader.assemble(
                ContentFiles.NONE.withRules(Map.of(Identifier.fromNamespaceAndPath("pack", "moody"), bad)), 2, problems::add);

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

        var content = ContentLoader.assemble(ContentFiles.NONE.withMaterials(
                Map.of(Identifier.fromNamespaceAndPath("a", "base"), base, Identifier.fromNamespaceAndPath("b", "override"), override)),
                2, problem -> { });

        var costs = content.materials().costOf(Map.of(ResourceId.parse("oak_planks"), 8L, ResourceId.parse("cobblestone"), 3L));
        assertThat(costs).containsEntry(MaterialKey.parse("#minecraft:logs"), 2L)
                .containsEntry(MaterialKey.parse("minecraft:cobblestone"), 6L);
    }

    @Test
    void building_types_read_templates_by_landscape_with_a_default() {
        var spec = ContentCodecs.BUILDING.parse(JsonOps.INSTANCE, json("""
                {"priority": 10, "when": "free_homes < 2",
                 "templates": {"plains": ["minecraft:village/plains/houses/plains_small_house_1"]},
                 "default": ["minecraft:village/plains/houses/plains_small_house_2"]}
                """)).getOrThrow();

        var content = ContentLoader.assemble(ContentFiles.NONE.withBuildings(
                Map.of(Identifier.fromNamespaceAndPath("citymustgrow", "house"), spec)), 2, problem -> { });

        var house = content.buildings().getFirst();
        assertThat(house.id()).isEqualTo(ResourceId.parse("citymustgrow:house"));
        assertThat(house.priority()).isEqualTo(10);
        assertThat(house.templatesFor(Landscape.PLAINS))
                .containsExactly(ResourceId.parse("village/plains/houses/plains_small_house_1"));
        assertThat(house.templatesFor(Landscape.DESERT))
                .containsExactly(ResourceId.parse("village/plains/houses/plains_small_house_2"));
    }

    @Test
    void a_building_may_require_a_cartographer_level_from_one_to_five() {
        var tower = ContentCodecs.BUILDING.parse(JsonOps.INSTANCE, json("""
                {"when": "population >= 8", "default": ["minecraft:village/plains/town_centers/plains_fountain_01"],
                 "requires_cartographer_level": 2}
                """)).getOrThrow();
        var plain = ContentCodecs.BUILDING.parse(JsonOps.INSTANCE, json("{\"when\": \"population >= 8\"}")).getOrThrow();

        assertThat(tower.requiresCartographerLevel()).isEqualTo(2);
        assertThat(plain.requiresCartographerLevel()).isZero();
        assertThat(ContentCodecs.BUILDING.parse(JsonOps.INSTANCE,
                json("{\"when\": \"population >= 8\", \"requires_cartographer_level\": 6}")).result()).isEmpty();
    }

    @Test
    void a_building_may_wait_for_a_village_level() {
        var market = ContentCodecs.BUILDING.parse(JsonOps.INSTANCE,
                json("{\"when\": \"population >= 6\", \"level\": 3}")).getOrThrow();
        var plain = ContentCodecs.BUILDING.parse(JsonOps.INSTANCE, json("{\"when\": \"population >= 6\"}")).getOrThrow();

        var content = ContentLoader.assemble(ContentFiles.NONE.withBuildings(Map.of(
                Identifier.fromNamespaceAndPath("citymustgrow", "market"), market,
                Identifier.fromNamespaceAndPath("citymustgrow", "hut"), plain)), 2, problem -> { });

        assertThat(content.buildings()).extracting(type -> type.id().path() + " " + type.level())
                .containsExactly("hut 1", "market 3");
        assertThat(ContentCodecs.BUILDING.parse(JsonOps.INSTANCE,
                json("{\"when\": \"population >= 6\", \"level\": 0}")).result()).isEmpty();
    }

    @Test
    void levels_are_named_after_the_level_they_lead_to_and_keep_the_words_of_what_they_ask() {
        var village = ContentCodecs.LEVEL.parse(JsonOps.INSTANCE,
                json("{\"requires\": [\"built.citymustgrow:town_hall >= 1\"]}")).getOrThrow();
        var town = ContentCodecs.LEVEL.parse(JsonOps.INSTANCE,
                json("{\"requires\": [\"population >= 8\", \"guards >= 1\", \"wall_closed >= 1\"]}")).getOrThrow();
        var problems = new ArrayList<String>();

        var content = ContentLoader.assemble(ContentFiles.NONE.withLevels(Map.of(
                Identifier.fromNamespaceAndPath("citymustgrow", "3"), town,
                Identifier.fromNamespaceAndPath("citymustgrow", "2"), village)), 2, problems::add);

        assertThat(problems).isEmpty();
        assertThat(content.levels().top()).isEqualTo(3);
        assertThat(content.levels().above(2).orElseThrow().requires())
                .extracting(com.devscafe.citymustgrow.core.rules.LevelRule.Requirement::text)
                .containsExactly("population >= 8", "guards >= 1", "wall_closed >= 1");
        assertThat(ContentCodecs.LEVEL.parse(JsonOps.INSTANCE, json("{\"requires\": [\"population >\"]}")).result())
                .isEmpty();
    }

    @Test
    void a_level_file_that_cannot_be_used_is_reported_and_the_levels_below_it_still_load() {
        var fine = ContentCodecs.LEVEL.parse(JsonOps.INSTANCE, json("{\"requires\": [\"population >= 2\"]}")).getOrThrow();
        var moody = ContentCodecs.LEVEL.parse(JsonOps.INSTANCE, json("{\"requires\": [\"mood >= 2\"]}")).getOrThrow();
        var problems = new ArrayList<String>();

        var content = ContentLoader.assemble(ContentFiles.NONE.withLevels(Map.of(
                Identifier.fromNamespaceAndPath("pack", "2"), fine,
                Identifier.fromNamespaceAndPath("pack", "3"), moody,
                Identifier.fromNamespaceAndPath("pack", "4"), fine,
                Identifier.fromNamespaceAndPath("pack", "capital"), fine,
                Identifier.fromNamespaceAndPath("pack", "1"), fine)), 2, problems::add);

        assertThat(content.levels().top()).isEqualTo(2);
        assertThat(problems).hasSize(4)
                .anyMatch(problem -> problem.contains("pack:capital"))
                .anyMatch(problem -> problem.contains("pack:1"))
                .anyMatch(problem -> problem.contains("level 3 reads unknown metrics: mood"))
                .anyMatch(problem -> problem.contains("level 4 can never be reached"));
        assertThat(ContentLoader.assemble(ContentFiles.NONE, 2, problems::add).levels().top()).isEqualTo(1);
    }

    @Test
    void unknown_landscapes_are_rejected_and_unknown_metrics_reported() {
        assertThat(ContentCodecs.BUILDING.parse(JsonOps.INSTANCE, json("""
                {"when": "free_homes < 2", "templates": {"moon": []}}
                """)).error()).isPresent();
        var moody = ContentCodecs.BUILDING.parse(JsonOps.INSTANCE, json("""
                {"when": "mood < 2", "default": ["minecraft:a"]}
                """)).getOrThrow();
        var problems = new ArrayList<String>();

        var content = ContentLoader.assemble(ContentFiles.NONE.withBuildings(
                Map.of(Identifier.fromNamespaceAndPath("pack", "temple"), moody)), 2, problems::add);

        assertThat(content.buildings()).isEmpty();
        assertThat(problems).singleElement().asString().contains("pack:temple").contains("mood");
    }

    @Test
    void defense_limits_come_from_the_data_pack_and_default_when_absent() {
        var spec = ContentCodecs.DEFENSE.parse(JsonOps.INSTANCE,
                json("{\"limits\": {\"leash_radius\": 50, \"max_hostiles\": 5}}")).getOrThrow();

        assertThat(spec.extras().limits()).isEqualTo(new DefenseSettings.Limits(50, 5, DefenseSettings.Limits.DEFAULT.maxRelayHops()));
        assertThat(ContentCodecs.DEFENSE.parse(JsonOps.INSTANCE, json("{}")).getOrThrow().extras().limits())
                .isEqualTo(DefenseSettings.Limits.DEFAULT);
        assertThat(ContentCodecs.DEFENSE.parse(JsonOps.INSTANCE, json("{\"limits\": {\"leash_radius\": 0}}")).result()).isEmpty();
        var healing = ContentCodecs.DEFENSE.parse(JsonOps.INSTANCE, json(
                "{\"healing\": {\"range\": 6, \"cost\": [{\"item\": \"bread\", \"amount\": 2}]}}")).getOrThrow().extras().healing();
        assertThat(healing.range()).isEqualTo(6);
        assertThat(healing.cost()).hasSize(1);
        assertThat(healing.cooldownTicks()).isEqualTo(com.devscafe.citymustgrow.core.defense.Healing.defaults().cooldownTicks());
    }

    @Test
    void defense_tuning_is_optional_and_a_later_file_overrides_an_earlier_one() {
        var base = ContentCodecs.DEFENSE.parse(JsonOps.INSTANCE, json("""
                {"danger_radius": 20, "guard_cost": [{"item": "minecraft:emerald", "amount": 10}]}
                """)).getOrThrow();
        var override = ContentCodecs.DEFENSE.parse(JsonOps.INSTANCE, json("{}")).getOrThrow();

        assertThat(base.dangerRadius()).isEqualTo(20);
        assertThat(base.guardCost()).containsExactly(new GuardRecruitment.Price(ResourceId.parse("emerald"), 10));
        assertThat(override).isEqualTo(ContentCodecs.DEFENSE.parse(JsonOps.INSTANCE, json("{}")).getOrThrow());

        var content = ContentLoader.assemble(ContentFiles.NONE.withDefense(
                Map.of(Identifier.fromNamespaceAndPath("a", "base"), base,
                        Identifier.fromNamespaceAndPath("b", "override"), override)), 2, problem -> { });

        assertThat(content.defense()).isEqualTo(DefenseSettings.defaults());
        assertThat(content.recruitment()).isEqualTo(GuardRecruitment.defaults());
    }

    @Test
    void no_defense_file_falls_back_to_the_hardcoded_defaults() {
        var content = ContentLoader.assemble(ContentFiles.NONE, 2, problem -> { });

        assertThat(content.defense()).isEqualTo(DefenseSettings.defaults());
        assertThat(content.recruitment()).isEqualTo(GuardRecruitment.defaults());
    }

    @Test
    void parses_a_production_chain_with_defaults() {
        var spec = ContentCodecs.CHAIN.parse(JsonOps.INSTANCE, json("""
                {"job": "minecraft:toolsmith", "inputs": {"minecraft:iron_ingot": 3, "minecraft:stick": 2},
                 "outputs": {"minecraft:iron_pickaxe": 1}}
                """)).getOrThrow();

        assertThat(spec.job()).isEqualTo(ResourceId.parse("toolsmith"));
        assertThat(spec.minLevel()).isEqualTo(1);
        assertThat(spec.maturityDays()).isEqualTo(2);
        assertThat(spec.batchesPerWorker()).isEqualTo(1);
        assertThat(spec.inputs()).containsEntry(ResourceId.parse("iron_ingot"), 3L);
    }

    @Test
    void chains_refuse_levels_out_of_range_and_non_positive_amounts() {
        assertThat(ContentCodecs.CHAIN.parse(JsonOps.INSTANCE, json("""
                {"job": "minecraft:toolsmith", "min_level": 6, "inputs": {"a": 1}, "outputs": {"b": 1}}
                """)).error()).isPresent();
        assertThat(ContentCodecs.CHAIN.parse(JsonOps.INSTANCE, json("""
                {"job": "minecraft:toolsmith", "inputs": {"a": 0}, "outputs": {"b": 1}}
                """)).error()).isPresent();
    }

    @Test
    void parses_windfalls_with_the_default_settings_when_none_are_given() {
        var table = ContentCodecs.WINDFALLS.parse(JsonOps.INSTANCE, json("""
                {"entries": [{"item": "minecraft:diamond", "weight": 2, "min": 1, "max": 3}], "village_per_week": 2}
                """)).getOrThrow();

        assertThat(table.entries()).hasSize(1);
        assertThat(table.villagePerWeek()).isEqualTo(2);
        assertThat(table.cooldownDays()).isEqualTo(com.devscafe.citymustgrow.core.network.Windfalls.NONE.cooldownDays());
    }

    @Test
    void a_windfall_that_cannot_be_won_or_a_guarantee_before_the_cooldown_is_refused() {
        assertThat(ContentCodecs.WINDFALLS.parse(JsonOps.INSTANCE, json("""
                {"entries": [{"item": "minecraft:diamond", "min": 3, "max": 1}]}
                """)).error()).isPresent();
        assertThat(ContentCodecs.WINDFALLS.parse(JsonOps.INSTANCE, json("""
                {"cooldown_days": 10, "guarantee_days": 5}
                """)).error()).isPresent();
    }
}
