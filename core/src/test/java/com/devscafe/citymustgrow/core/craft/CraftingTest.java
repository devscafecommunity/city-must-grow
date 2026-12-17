package com.devscafe.citymustgrow.core.craft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.network.NetworkFixture;
import com.devscafe.citymustgrow.core.sim.Crafting;
import com.devscafe.citymustgrow.core.sim.DayContext;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class CraftingTest {

    private static final ResourceId SMITH = ResourceId.parse("toolsmith");
    private static final ResourceId ORE = ResourceId.parse("raw_iron");
    private static final ResourceId INGOT = ResourceId.parse("iron_ingot");
    private static final ResourceId TOOL = ResourceId.parse("iron_pickaxe");

    private final CraftingContext context = new CraftingContext();

    private Chain smelting(int minLevel, int maturity) {
        return new Chain(ResourceId.parse("smelt"), SMITH, minLevel, new TreeMap<>(Map.of(ORE, 2L)),
                new TreeMap<>(Map.of(INGOT, 3L)), maturity, 2);
    }

    private Village village(int smiths, long ore) {
        var village = NetworkFixture.village(1, 0, 10, Map.of(ORE, ore));
        village.workforce().assign(Map.of(SMITH, smiths));
        return village;
    }

    private void day(Village village, Chain chain, long day) {
        new Crafting(new Crafts(java.util.List.of(chain)), context).simulateDay(village, new DayContext(day, SimRandom.seeded(1)));
    }

    @Test
    void workers_turn_inputs_into_outputs_in_whole_batches() {
        var village = village(1, 9);

        day(village, smelting(1, 0), 0);

        // One smith makes two batches a day: 4 ore into 6 ingots; the rest waits.
        assertThat(village.stockpile().amount(ORE)).isEqualTo(5);
        assertThat(village.stockpile().amount(INGOT)).isEqualTo(6);
    }

    @Test
    void a_workshop_s_chain_is_made_by_the_craftsmen_who_worked_there_today_whatever_the_workforce() {
        var forge = ResourceId.parse("citymustgrow:forge");
        var chain = new Chain(ResourceId.parse("smelt"), SMITH, 1, new TreeMap<>(Map.of(ORE, 2L)),
                new TreeMap<>(Map.of(INGOT, 3L)), 0, 1, java.util.Optional.of(forge));
        var village = village(5, 20);

        // Five abstract smiths, but nobody worked at the forge: nothing.
        day(village, chain, 0);
        assertThat(village.stockpile().amount(INGOT)).isZero();

        // Two craftsmen at the workshop's two workstations (its second grade): two batches.
        context.observeCraftsmen(village.id(), SMITH, 2);
        day(village, chain, 1);
        assertThat(village.stockpile().amount(INGOT)).isEqualTo(6);
        assertThat(context.craftsmen(village.id(), SMITH)).isEqualTo(2);

        context.forget(village.id());
        assertThat(context.craftsmen(village.id(), SMITH)).isZero();
    }

    @Test
    void the_raw_material_waits_its_maturity_days_in_stock_first() {
        var village = village(1, 20);
        var chain = smelting(1, 3);

        for (int day = 0; day < 3; day++) {
            day(village, chain, day);
            assertThat(village.stockpile().amount(INGOT)).as("day %d", day).isZero();
        }
        day(village, chain, 3);

        assertThat(village.stockpile().amount(INGOT)).isEqualTo(6);
        assertThat(village.life().readySince(chain.id())).isEmpty();
        day(village, chain, 4); // and then it waits again
        assertThat(village.stockpile().amount(INGOT)).isEqualTo(6);
    }

    @Test
    void running_out_of_input_restarts_the_wait() {
        var village = village(1, 20);
        var chain = smelting(1, 3);
        day(village, chain, 0);
        day(village, chain, 1);
        village.stockpile().withdrawUpTo(ORE, 20);

        day(village, chain, 2);
        village.stockpile().deposit(ORE, 20);
        day(village, chain, 3);
        day(village, chain, 5);

        assertThat(village.stockpile().amount(INGOT)).isZero(); // waited from day 3, not from day 0
        day(village, chain, 6);
        assertThat(village.stockpile().amount(INGOT)).isEqualTo(6);
    }

    @Test
    void without_a_living_employed_worker_the_chain_stops() {
        var village = village(0, 20);

        day(village, smelting(1, 0), 0);

        assertThat(village.stockpile().amount(INGOT)).isZero();
        assertThat(village.stockpile().amount(ORE)).isEqualTo(20);
    }

    @Test
    void the_best_worker_must_have_the_required_level() {
        var village = village(2, 20);
        var chain = smelting(3, 0);

        day(village, chain, 0);
        assertThat(village.stockpile().amount(INGOT)).isZero();
        context.observeLevel(village.id(), SMITH, 2);
        day(village, chain, 1);
        assertThat(village.stockpile().amount(INGOT)).isZero();
        context.observeLevel(village.id(), SMITH, 3);
        day(village, chain, 2);

        assertThat(village.stockpile().amount(INGOT)).isEqualTo(12); // 2 smiths * 2 batches * 3
    }

    @Test
    void what_the_village_keeps_back_for_its_own_needs_is_never_crafted() {
        var village = village(3, 10);
        context.reserve(village.id(), ORE, 7);

        day(village, smelting(1, 0), 0);

        assertThat(village.stockpile().amount(ORE)).isEqualTo(8); // 3 free ore: one batch of 2
        assertThat(village.stockpile().amount(INGOT)).isEqualTo(3);
        assertThat(village.stockpile().amount(ORE)).isGreaterThanOrEqualTo(7);
    }

    @Test
    void a_chain_may_use_several_inputs_and_outputs() {
        var chain = new Chain(ResourceId.parse("tools"), SMITH, 1, new TreeMap<>(Map.of(INGOT, 3L, ResourceId.parse("stick"), 2L)),
                new TreeMap<>(Map.of(TOOL, 1L)), 0, 1);
        var village = NetworkFixture.village(1, 0, 10, Map.of(INGOT, 7L, ResourceId.parse("stick"), 3L));
        village.workforce().assign(Map.of(SMITH, 5));

        day(village, chain, 0);

        assertThat(village.stockpile().amount(TOOL)).isEqualTo(1); // sticks for one batch only
        assertThat(village.stockpile().amount(INGOT)).isEqualTo(4);
    }

    @Test
    void the_wait_is_saved_with_the_village() {
        var village = village(1, 20);
        var chain = smelting(1, 3);
        day(village, chain, 5);

        var restored = Village.restore(village.snapshot());

        assertThat(restored.life().readySince(chain.id())).hasValue(5);
        assertThat(restored.snapshot()).isEqualTo(village.snapshot());
    }

    @Test
    void a_chain_turns_something_into_something() {
        assertThatThrownBy(() -> new Chain(ResourceId.parse("x"), SMITH, 1, new TreeMap<>(), new TreeMap<>(Map.of(INGOT, 1L)), 0, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Chain(ResourceId.parse("x"), SMITH, 6, new TreeMap<>(Map.of(ORE, 1L)),
                new TreeMap<>(Map.of(INGOT, 1L)), 0, 1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void a_forgotten_village_leaves_no_levels_or_reserves() {
        var village = village(1, 5);
        context.observeLevel(village.id(), SMITH, 4);
        context.reserve(village.id(), ORE, 3);

        context.forget(village.id());

        assertThat(context.level(village.id(), SMITH)).isEqualTo(CraftingContext.UNSEEN_LEVEL);
        assertThat(context.reserved(village.id(), ORE)).isZero();
    }
}
