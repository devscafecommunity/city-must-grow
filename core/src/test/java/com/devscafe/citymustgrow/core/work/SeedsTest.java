package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import org.junit.jupiter.api.Test;

/** What a village sows: the crop it holds least of, never its last carrot or potato (R1.11). */
class SeedsTest {

    private static final ResourceId WHEAT = ResourceId.parse("wheat");
    private static final ResourceId WHEAT_SEEDS = ResourceId.parse("wheat_seeds");
    private static final ResourceId CARROT = ResourceId.parse("carrot");
    private static final ResourceId POTATO = ResourceId.parse("potato");
    private static final ResourceId BREAD = ResourceId.parse("bread");

    private final Stockpile stock = new Stockpile();
    private final Seeds seeds = Seeds.vanilla(stock);

    @Test
    void sows_the_crop_the_village_holds_least_of() {
        stock.deposit(WHEAT_SEEDS, 5);
        stock.deposit(WHEAT, 20);
        stock.deposit(CARROT, 4);

        assertThat(seeds.take()).contains(CARROT);
        assertThat(stock.amount(CARROT)).isEqualTo(3);
    }

    @Test
    void bread_counts_as_wheat() {
        stock.deposit(WHEAT_SEEDS, 5);
        stock.deposit(BREAD, 10);
        stock.deposit(POTATO, 6);

        assertThat(seeds.take()).contains(POTATO);
    }

    @Test
    void the_last_carrot_is_never_sown() {
        stock.deposit(CARROT, 1);

        assertThat(seeds.any()).isFalse();
        assertThat(seeds.take()).isEmpty();
        assertThat(stock.amount(CARROT)).isEqualTo(1);
    }

    @Test
    void a_seed_that_could_not_be_sown_goes_back() {
        stock.deposit(WHEAT_SEEDS, 1);

        var seed = seeds.take().orElseThrow();
        assertThat(stock.amount(WHEAT_SEEDS)).isZero();
        seeds.giveBack(seed);

        assertThat(stock.amount(WHEAT_SEEDS)).isEqualTo(1);
    }
}
