package com.devscafe.citymustgrow.common.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.arms.Armoury;
import com.devscafe.citymustgrow.core.commerce.LuxuryGoods;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

/** The trades' data as shipped (decision comercios): every good priced, drawn, named and said where it is from. */
class ShippedCommerceTest {

    private static final Path ROOT = Path.of("..");
    private static final Path ASSETS = ROOT.resolve("client-common/src/main/resources/assets/citymustgrow");
    private static final Path DATA = ROOT.resolve("common/src/main/resources/data/citymustgrow/citymustgrow");

    @Test
    void a_good_sold_far_from_where_it_is_made_is_a_trade_run() {
        var silk = ResourceId.parse("citymustgrow:silk");
        assertThat(Commerce.isRun(silk, Landscape.PLAINS)).isTrue();
        assertThat(Commerce.isRun(silk, Landscape.JUNGLE)).isFalse();
        assertThat(Commerce.isRun(ResourceId.parse("minecraft:bread"), Landscape.PLAINS)).isFalse();
    }

    @Test
    void every_good_is_priced_drawn_and_named_in_both_languages() throws IOException {
        var prices = net.minecraft.util.GsonHelper.parse(Files.readString(DATA.resolve("price/goods.json"))).getAsJsonObject("prices");
        for (var good : LuxuryGoods.STANDARD.goods()) {
            var path = good.item().path();
            assertThat(prices.has(good.item().toString())).as(path + " priced").isTrue();
            assertThat(prices.getAsJsonObject(good.item().toString()).get("rarity").getAsDouble()).as(path + " welcomed").isPositive();
            assertThat(ASSETS.resolve("textures/item/" + path + ".png")).exists();
            assertThat(ASSETS.resolve("models/item/" + path + ".json")).exists();
            assertThat(ASSETS.resolve("items/" + path + ".json")).exists();
        }
        for (var language : List.of("en_us", "pt_pt")) {
            var words = net.minecraft.util.GsonHelper.parse(Files.readString(ASSETS.resolve("lang/" + language + ".json")));
            var keys = new ArrayList<String>(List.of("citymustgrow.goods.from", "citymustgrow.goods.worth", "item.citymustgrow.horse_deed",
                    "item.citymustgrow.horse_deed.of", "citymustgrow.stall.title"));
            LuxuryGoods.STANDARD.goods().forEach(good -> keys.add("item.citymustgrow." + good.item().path()));
            for (var landscape : Landscape.values()) {
                keys.add(LuxuryItems.landscapeKey(landscape));
            }
            for (var grade : com.devscafe.citymustgrow.core.commerce.HorseGrade.values()) {
                keys.add(HorseDeeds.gradeKey(grade));
            }
            for (var coat : List.of("white", "creamy", "chestnut", "brown", "black", "gray", "dark_brown")) {
                keys.add("citymustgrow.horse.coat." + coat);
            }
            for (var key : keys) {
                assertThat(words.has(key)).as(language + " " + key).isTrue();
            }
        }
    }

    @Test
    void a_goods_lore_names_the_landscapes_it_is_made_in() {
        var silk = LuxuryGoods.STANDARD.find(ResourceId.parse("citymustgrow:silk")).orElseThrow();
        var lore = LuxuryItems.lore(silk);

        assertThat(lore.lines()).hasSize(2);
        var from = (TranslatableContents) lore.lines().getFirst().getContents();
        assertThat(from.getKey()).isEqualTo("citymustgrow.goods.from");
        var places = from.getArgs()[0].toString();
        assertThat(places).contains("citymustgrow.landscape.jungle", "citymustgrow.landscape.cherry");
    }

    @Test
    void the_smiths_stalls_sell_only_the_mods_weapons_and_vanilla_things() throws IOException {
        var weapons = new TreeSet<String>();
        Armoury.DEFAULT.weapons().forEach(weapon -> weapons.add("citymustgrow:" + weapon.id()));
        for (var trade : List.of("weaponsmith", "armorer")) {
            var file = net.minecraft.util.GsonHelper.parse(Files.readString(DATA.resolve("offers/stall/" + trade + ".json")));
            var sold = new TreeSet<String>();
            file.getAsJsonObject("levels").entrySet().forEach(level -> level.getValue().getAsJsonArray().forEach(offer ->
                    sold.add(offer.getAsJsonObject().getAsJsonObject("gives").get("id").getAsString())));
            assertThat(sold).as(trade).allSatisfy(item -> assertThat(item.startsWith("minecraft:") || weapons.contains(item))
                    .as(item).isTrue());
            assertThat(sold).as(trade).anySatisfy(item -> assertThat(weapons).contains(item));
        }
        assertThat(WaresStall.wares(ResourceId.parse("minecraft:weaponsmith"))).isEqualTo(ResourceId.parse("citymustgrow:stall/weaponsmith"));
    }

    @Test
    void the_shipped_paths_resolve_from_the_module() throws URISyntaxException {
        assertThat(DATA.resolve("offers/horse_dealer.json")).exists();
        assertThat(DATA.resolve("chain/stables_saddles.json")).exists();
    }
}
