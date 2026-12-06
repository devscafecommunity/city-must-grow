package com.devscafe.citymustgrow.client.market;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.client.market.MarketBrowser.Category;
import com.devscafe.citymustgrow.client.market.MarketBrowser.Sort;
import com.devscafe.citymustgrow.protocol.MarketOffer.Good;
import com.devscafe.citymustgrow.protocol.MarketOffer.Interest;
import com.devscafe.citymustgrow.protocol.MarketOffer.Mood;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MarketBrowserTest {

    private static Good good(String item, long stock, long milliPrice, Interest interest, long wanted) {
        return new Good(item, stock, 0, milliPrice, 64, 1, 64, 2, Mood.USUAL, false, wanted, interest, 100, milliPrice,
                100, 100);
    }

    private static final Good BREAD = good("minecraft:bread", 10, 200, Interest.FOOD, 30);
    private static final Good STONE = good("minecraft:stone", 900, 20, Interest.BUILDING, 120);
    private static final Good IRON = good("minecraft:iron_ingot", 50, 2500, Interest.RARE, 0);
    private static final Good SWORD = good("minecraft:iron_sword", 3, 9000, Interest.NONE, 0);
    private static final List<Good> ALL = List.of(STONE, BREAD, IRON, SWORD);
    private static final Map<Good, Category> KIND = Map.of(BREAD, Category.FOOD, STONE, Category.BLOCKS,
            IRON, Category.OTHER, SWORD, Category.GEAR);
    private static final Map<Good, String> NAME = Map.of(BREAD, "Pão", STONE, "Pedra", IRON, "Lingote de ferro",
            SWORD, "Espada de ferro");

    private static List<Good> visible(Category category, String search, Sort sort) {
        return MarketBrowser.visible(ALL, category, search, sort, KIND::get, NAME::get);
    }

    @Test
    void tabs_show_what_the_village_asks_for_or_one_kind_of_item() {
        assertThat(visible(Category.ALL, "", Sort.USUAL)).containsExactly(STONE, BREAD, IRON, SWORD);
        assertThat(visible(Category.WANTED, "", Sort.USUAL)).containsExactly(STONE, BREAD);
        assertThat(visible(Category.FOOD, "", Sort.USUAL)).containsExactly(BREAD);
        assertThat(visible(Category.GEAR, "", Sort.USUAL)).containsExactly(SWORD);
    }

    @Test
    void search_reads_the_shown_name_and_the_id_whatever_the_case() {
        assertThat(visible(Category.ALL, "  FERRO ", Sort.USUAL)).containsExactly(IRON, SWORD);
        assertThat(visible(Category.ALL, "ingot", Sort.USUAL)).containsExactly(IRON);
        assertThat(visible(Category.FOOD, "ferro", Sort.USUAL)).isEmpty();
    }

    @Test
    void sorts_by_name_price_or_stock() {
        assertThat(visible(Category.ALL, "", Sort.NAME)).containsExactly(SWORD, IRON, BREAD, STONE);
        assertThat(visible(Category.ALL, "", Sort.PRICE)).containsExactly(SWORD, IRON, BREAD, STONE);
        assertThat(visible(Category.ALL, "", Sort.STOCK)).containsExactly(STONE, IRON, BREAD, SWORD);
        assertThat(Sort.STOCK.next()).isEqualTo(Sort.USUAL);
    }

    @Test
    void pages_split_the_list_and_never_run_past_its_end() {
        assertThat(MarketBrowser.pages(0, 7)).isEqualTo(1);
        assertThat(MarketBrowser.pages(15, 7)).isEqualTo(3);
        assertThat(MarketBrowser.page(ALL, 1, 3)).containsExactly(SWORD);
        assertThat(MarketBrowser.page(ALL, 9, 3)).containsExactly(SWORD);
        assertThat(MarketBrowser.page(List.of(), 0, 3)).isEmpty();
    }
}
