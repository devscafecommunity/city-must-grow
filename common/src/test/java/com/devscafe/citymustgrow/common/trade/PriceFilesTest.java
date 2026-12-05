package com.devscafe.citymustgrow.common.trade;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.mojang.serialization.JsonOps;
import java.net.URISyntaxException;
import java.nio.file.Files;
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

class PriceFilesTest {

    private static final ResourceId IRON = ResourceId.parse("iron_ingot");

    private static PriceFiles.PriceFile parse(String json) {
        return PriceFiles.FILE.parse(JsonOps.INSTANCE, GsonHelper.parse(json)).getOrThrow();
    }

    @Test
    void reads_base_price_and_targets_with_defaults() {
        var file = parse("""
                {"prices": {"minecraft:iron_ingot": {"base": 0.25, "target": 256, "per_villager": 16},
                            "minecraft:bread": {"base": 0.2}}}""");

        assertThat(file.prices()).containsEntry(IRON, new PriceFiles.PriceSpec(0.25, 256, 16))
                .containsEntry(ResourceId.parse("bread"), new PriceFiles.PriceSpec(0.2, PriceFiles.DEFAULT_TARGET, 0));
    }

    @Test
    void rejects_prices_that_are_not_positive() {
        var result = PriceFiles.FILE.parse(JsonOps.INSTANCE, GsonHelper.parse("""
                {"prices": {"minecraft:iron_ingot": {"base": 0}}}"""));
        var tooDear = PriceFiles.FILE.parse(JsonOps.INSTANCE, GsonHelper.parse("""
                {"prices": {"minecraft:iron_ingot": {"base": 5000}}}"""));

        assertThat(result.isError()).isTrue();
        assertThat(tooDear.isError()).isTrue();
    }

    @Test
    void later_files_override_earlier_ones_and_the_currency_is_refused() {
        var problems = new ArrayList<String>();
        var a = parse("""
                {"prices": {"minecraft:iron_ingot": {"base": 0.25}, "minecraft:emerald": {"base": 1}}}""");
        var b = parse("""
                {"prices": {"minecraft:iron_ingot": {"base": 0.5}}}""");

        var prices = PriceFiles.assemble(Map.of(Identifier.parse("z:late"), b, Identifier.parse("a:early"), a), problems::add);

        assertThat(prices.find(IRON)).map(TradeGood::basePrice).contains(0.5);
        assertThat(prices.find(Market.CURRENCY)).isEmpty();
        assertThat(problems).singleElement().asString().contains("a:early", "emerald");
    }

    @Test
    void shipped_prices_load_without_problems() throws URISyntaxException {
        var anyFile = PriceFilesTest.class.getResource("/data/citymustgrow/citymustgrow/price/vanilla.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        var problems = new ArrayList<String>();
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            var prices = PriceFiles.load(resources, problems::add);

            assertThat(problems).isEmpty();
            assertThat(prices.goods()).hasSizeGreaterThan(10);
            assertThat(prices.find(IRON)).isPresent();
        }
    }

    @Test
    void stalls_list_each_professions_goods_and_a_later_file_replaces_an_items_stalls() {
        var farmer = ResourceId.parse("farmer");
        var early = new PriceFiles.PriceFile(Map.of(
                ResourceId.parse("bread"), new PriceFiles.PriceSpec(0.2, 64, 0, List.of(farmer)),
                IRON, new PriceFiles.PriceSpec(0.25, 64, 0, List.of(farmer))));
        var late = new PriceFiles.PriceFile(Map.of(IRON, new PriceFiles.PriceSpec(0.25, 64, 0, List.of(ResourceId.parse("armorer")))));

        var stalls = PriceFiles.stalls(Map.of(Identifier.parse("a:early"), early, Identifier.parse("z:late"), late));

        assertThat(stalls.get(farmer)).containsExactly(ResourceId.parse("bread"));
        assertThat(stalls.get(ResourceId.parse("armorer"))).containsExactly(IRON);
    }

    @Test
    void the_shipped_prices_give_every_vanilla_stall_something_to_show() throws Exception {
        var text = Files.readString(Path.of(System.getProperty("user.dir"))
                .resolve("src/main/resources/data/citymustgrow/citymustgrow/price/vanilla.json"));
        for (var profession : List.of("armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher",
                "leatherworker", "librarian", "mason", "shepherd", "toolsmith", "weaponsmith")) {
            assertThat(text).as(profession).contains("\"minecraft:" + profession + "\"");
        }
    }

    @Test
    void rare_goods_carry_their_rarity_and_a_later_file_can_clear_it() {
        var diamond = ResourceId.parse("diamond");
        var file = parse("""
                {"prices": {"minecraft:diamond": {"base": 1.0, "rarity": 3}, "minecraft:iron_ingot": {"base": 0.25}}}""");
        var late = parse("""
                {"prices": {"minecraft:iron_ingot": {"base": 0.25, "rarity": 1}}}""");
        var cleared = parse("""
                {"prices": {"minecraft:diamond": {"base": 1.0}}}""");

        var rarities = PriceFiles.rarities(Map.of(Identifier.parse("a:early"), file, Identifier.parse("z:late"), late));
        var catalogue = new PriceFiles.Catalogue(PriceFiles.assemble(Map.of(), unused -> { }), Map.of(), rarities);

        assertThat(file.prices().get(diamond).rarity()).isEqualTo(3);
        assertThat(file.prices().get(IRON).rarity()).isZero();
        assertThat(catalogue.rarity(diamond)).isEqualTo(3);
        assertThat(catalogue.rarity(IRON)).isEqualTo(1);
        assertThat(catalogue.rarity(ResourceId.parse("dirt"))).isZero();
        assertThat(PriceFiles.rarities(Map.of(Identifier.parse("a:early"), file, Identifier.parse("z:late"), cleared)))
                .doesNotContainKey(diamond);
        assertThat(PriceFiles.FILE.parse(JsonOps.INSTANCE, GsonHelper.parse("""
                {"prices": {"minecraft:diamond": {"base": 1.0, "rarity": -1}}}""")).isError()).isTrue();
    }
}
