package com.devscafe.citymustgrow.common.request;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.trade.PriceFiles;
import com.devscafe.citymustgrow.core.request.Quality;
import com.devscafe.citymustgrow.core.request.RareEnchant;
import com.devscafe.citymustgrow.core.request.RequestDesk;
import com.devscafe.citymustgrow.core.request.RequestRules;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.mojang.serialization.JsonOps;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

class RequestFilesTest {

    private static final ResourceId SMITH = ResourceId.parse("toolsmith");

    private static RequestRules parse(String json) {
        return RequestFiles.RULES.parse(JsonOps.INSTANCE, GsonHelper.parse(json)).getOrThrow();
    }

    @Test
    void reads_options_and_rare_enchantments_with_defaults() {
        var rules = parse("""
                {"professions": {"minecraft:toolsmith": [
                    {"item": "minecraft:iron_pickaxe", "materials": {"minecraft:iron_ingot": 3, "minecraft:stick": 2}, "min_level": 3, "vanilla_base": 3}]},
                 "rare": [{"enchantment": "minecraft:mending"}]}""");

        var option = rules.option(SMITH, ResourceId.parse("iron_pickaxe")).orElseThrow();
        assertThat(option.minLevel()).isEqualTo(3);
        assertThat(option.vanillaBase()).isEqualTo(3);
        assertThat(option.materials()).containsEntry(ResourceId.parse("iron_ingot"), 3).containsEntry(ResourceId.parse("stick"), 2);
        assertThat(rules.rareEnchant(RareEnchant.MENDING)).map(RareEnchant::minLevel).contains(5);
        assertThat(rules.limits()).isEqualTo(RequestRules.Limits.defaults());
        assertThat(rules.windowTops()).isEqualTo(RequestRules.DEFAULT_WINDOW_TOPS);
    }

    @Test
    void refuses_nonsense_instead_of_loading_it() {
        assertThat(RequestFiles.RULES.parse(JsonOps.INSTANCE, GsonHelper.parse("""
                {"professions": {"minecraft:toolsmith": [{"item": "minecraft:iron_axe", "materials": {}}]}}""")).error()).isPresent();
        assertThat(RequestFiles.RULES.parse(JsonOps.INSTANCE, GsonHelper.parse("""
                {"professions": {"minecraft:toolsmith": [{"item": "minecraft:iron_axe", "materials": {"minecraft:stick": 0}}]}}"""))
                .error()).isPresent();
        assertThat(RequestFiles.RULES.parse(JsonOps.INSTANCE, GsonHelper.parse("""
                {"premium_permille": 500}""")).error()).as("below the vanilla route").isPresent();
        assertThat(RequestFiles.RULES.parse(JsonOps.INSTANCE, GsonHelper.parse("""
                {"window_tops": [9, 12]}""")).error()).as("one window per villager level").isPresent();
        assertThat(RequestFiles.RULES.parse(JsonOps.INSTANCE, GsonHelper.parse("""
                {"limits": {"weekly_per_player": 0}}""")).error()).isPresent();
    }

    @Test
    void a_window_above_vanilla_is_clamped_to_it() {
        var rules = parse("""
                {"window_tops": [30, 40, 50, 99, 1000]}""");

        for (int level = 1; level <= 5; level++) {
            assertThat(rules.window(level).max()).isEqualTo(Quality.VANILLA_MAX);
        }
    }

    @Test
    void files_merge_in_id_order_with_later_options_replacing_and_the_last_numbers_winning() {
        var early = parse("""
                {"professions": {"minecraft:toolsmith": [
                    {"item": "minecraft:iron_axe", "materials": {"minecraft:iron_ingot": 3}, "vanilla_base": 1},
                    {"item": "minecraft:iron_shovel", "materials": {"minecraft:iron_ingot": 1}, "vanilla_base": 2}]},
                 "rare": [{"enchantment": "minecraft:silk_touch", "surcharge": 5}, {"enchantment": "minecraft:mending", "surcharge": 30}],
                 "work_ticks": 100}""");
        var late = parse("""
                {"professions": {"minecraft:toolsmith": [{"item": "minecraft:iron_axe", "materials": {"minecraft:iron_ingot": 5}, "vanilla_base": 9}]},
                 "rare": [{"enchantment": "minecraft:mending", "surcharge": 50}],
                 "work_ticks": 600}""");

        var merged = RequestFiles.merge(Map.of(Identifier.parse("z:late"), late, Identifier.parse("a:early"), early));

        assertThat(merged.options(SMITH)).extracting(option -> option.item().toString())
                .containsExactly("minecraft:iron_axe", "minecraft:iron_shovel");
        assertThat(merged.option(SMITH, ResourceId.parse("iron_axe")).orElseThrow().vanillaBase()).isEqualTo(9);
        assertThat(merged.workTicks()).isEqualTo(600);
        assertThat(merged.rare()).extracting(rare -> rare.enchantment().toString())
                .as("mending first, then the others in id order").containsExactly("minecraft:mending", "minecraft:silk_touch");
        assertThat(merged.rareEnchant(RareEnchant.MENDING)).map(RareEnchant::surcharge).contains(50L);
        assertThat(RequestFiles.merge(Map.of())).isEqualTo(RequestRules.defaults());
    }

    private static MultiPackResourceManager shipped() throws URISyntaxException {
        var anyFile = RequestFilesTest.class.getResource("/data/citymustgrow/citymustgrow/request/vanilla.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        return new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack));
    }

    @Test
    void the_shipped_requests_load_without_problems_and_include_mending_for_the_last_level() throws URISyntaxException {
        var problems = new ArrayList<String>();
        try (var resources = shipped()) {
            var rules = RequestFiles.load(resources, problems::add);

            assertThat(problems).isEmpty();
            assertThat(rules.professions()).containsKeys(SMITH, ResourceId.parse("weaponsmith"), ResourceId.parse("armorer"));
            assertThat(rules.rareEnchant(RareEnchant.MENDING)).map(RareEnchant::minLevel).contains(5);
            assertThat(rules.windowTops()).allMatch(top -> top <= Quality.VANILLA_MAX);
        }
    }

    /** The invariant (R1.38) on the shipped data, with the shipped price files: never cheaper than the vanilla route. */
    @Test
    void no_shipped_request_is_cheaper_than_the_vanilla_route() throws URISyntaxException {
        var problems = new ArrayList<String>();
        try (var resources = shipped()) {
            var rules = RequestFiles.load(resources, problems::add);
            var prices = PriceFiles.load(resources, problems::add);
            assertThat(problems).isEmpty();
            int checked = 0;
            for (var entry : rules.professions().entrySet()) {
                for (var option : entry.getValue()) {
                    for (int level = option.minLevel(); level <= 5; level++) {
                        for (int grade = 0; grade < Quality.GRADES; grade++) {
                            var quote = RequestDesk.quote(rules, entry.getKey(), level, option.item(), grade, Optional.empty(),
                                    material -> prices.find(material).map(TradeGood::basePrice).map(p -> Math.round(p * 1000)).orElse(0L))
                                    .quote().orElseThrow();
                            long materials = option.materials().entrySet().stream().mapToLong(m -> m.getValue()
                                    * prices.find(m.getKey()).map(TradeGood::basePrice).map(p -> Math.round(p * 1000)).orElse(0L)).sum() / 1000;
                            for (int levels = quote.slice().min(); levels <= quote.slice().max(); levels++) {
                                assertThat(quote.fee() + materials)
                                        .as("%s %s level %d grade %d rolling %d", entry.getKey(), option.item(), level, grade, levels)
                                        .isGreaterThanOrEqualTo(RequestDesk.vanillaRoute(option, levels));
                                checked++;
                            }
                        }
                    }
                }
            }
            assertThat(checked).isGreaterThan(100);
        }
    }
}
