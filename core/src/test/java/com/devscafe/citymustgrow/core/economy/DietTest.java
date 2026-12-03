package com.devscafe.citymustgrow.core.economy;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DietTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId CARROT = ResourceId.parse("carrot");
    private static final ResourceId LOG = ResourceId.parse("oak_log");

    private final Diet diet = new Diet(Map.of(BREAD, 4, CARROT, 1), 2);

    @Test
    void measures_the_nutrition_stored_ignoring_non_food() {
        var stock = new Stockpile();
        stock.deposit(BREAD, 3);
        stock.deposit(CARROT, 5);
        stock.deposit(LOG, 100);

        assertThat(diet.nutritionIn(stock)).isEqualTo(17);
    }

    @Test
    void eating_takes_whole_items_and_reports_the_nutrition_eaten() {
        var stock = new Stockpile();
        stock.deposit(BREAD, 1);
        stock.deposit(CARROT, 10);

        long eaten = diet.eat(stock, 6);

        assertThat(eaten).isEqualTo(6);
        assertThat(stock.amount(BREAD) * 4 + stock.amount(CARROT)).isEqualTo(8);
    }

    @Test
    void eats_the_least_nutritious_food_first_to_avoid_waste() {
        var stock = new Stockpile();
        stock.deposit(BREAD, 2);
        stock.deposit(CARROT, 3);

        diet.eat(stock, 3);

        assertThat(stock.amount(CARROT)).isZero();
        assertThat(stock.amount(BREAD)).isEqualTo(2);
    }

    @Test
    void may_overshoot_by_less_than_one_item_but_never_eats_more_than_available() {
        var stock = new Stockpile();
        stock.deposit(BREAD, 1);

        assertThat(diet.eat(stock, 1)).isEqualTo(4);
        assertThat(diet.eat(stock, 10)).isZero();
    }

    @Test
    void daily_need_scales_with_population() {
        assertThat(diet.dailyNeed(7)).isEqualTo(14);
    }
}
