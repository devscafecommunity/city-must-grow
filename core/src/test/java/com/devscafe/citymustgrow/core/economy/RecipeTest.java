package com.devscafe.citymustgrow.core.economy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import org.junit.jupiter.api.Test;

class RecipeTest {

    private static final ResourceId WHEAT = ResourceId.parse("wheat");
    private static final ResourceId BREAD = ResourceId.parse("bread");

    @Test
    void crafts_as_many_times_as_the_stock_allows_and_keeps_the_rest() {
        var stock = new Stockpile();
        stock.deposit(WHEAT, 8);

        long made = Recipe.BREAD.craftAll(stock);

        assertThat(made).isEqualTo(2);
        assertThat(stock.amount(BREAD)).isEqualTo(2);
        assertThat(stock.amount(WHEAT)).isEqualTo(2);
    }

    @Test
    void nothing_happens_without_enough_input() {
        var stock = new Stockpile();
        stock.deposit(WHEAT, 2);

        assertThat(Recipe.BREAD.craftAll(stock)).isZero();
        assertThat(stock.amount(WHEAT)).isEqualTo(2);
    }

    @Test
    void counts_must_be_positive() {
        assertThatThrownBy(() -> new Recipe(WHEAT, 0, BREAD, 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
