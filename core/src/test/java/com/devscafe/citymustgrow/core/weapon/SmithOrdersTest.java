package com.devscafe.citymustgrow.core.weapon;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** What the village weaponsmith makes next and how its level shows in the work (decision forja-e-armas, section 5). */
class SmithOrdersTest {

    private static final Armoury ARMOURY = ArmouryTest.ARMOURY;
    private static final Arming SWORD = new Arming("sword", "steel", "common");
    private static final Arming SPEAR = new Arming("spear", "iron", "common");

    private static WeaponRecipe made(Arming of, String quality) {
        var recipe = of.recipe(ARMOURY, 1).orElseThrow();
        return new WeaponRecipe(recipe.family(), recipe.parts(), recipe.material(), quality, "smith", 1);
    }

    @Test
    void the_garrisons_first_unserved_need_comes_before_anything_for_sale() {
        assertThat(SmithOrders.next(List.of(SWORD, SPEAR), List.of(), List.of(SPEAR))).contains(SWORD);
        assertThat(SmithOrders.next(List.of(SWORD, SPEAR), List.of(made(SWORD, "common")), List.of(SWORD))).contains(SPEAR);
        // A held weapon serves one need: two soldiers who want swords need two.
        assertThat(SmithOrders.next(List.of(SWORD, SWORD), List.of(made(SWORD, "masterwork")), List.of(SPEAR))).contains(SWORD);
        // The quality asked is not held against the smith: a sword of the metal serves.
        assertThat(new Arming("sword", "steel", "tempered").servedBy(made(SWORD, "rusty"))).isTrue();
    }

    @Test
    void with_the_garrison_served_a_small_stock_is_made_for_sale_and_then_nothing() {
        assertThat(SmithOrders.next(List.of(), List.of(), List.of(SPEAR, SWORD))).contains(SPEAR);
        assertThat(SmithOrders.next(List.of(), List.of(made(SPEAR, "common")), List.of(SPEAR, SWORD))).contains(SWORD);
        assertThat(SmithOrders.next(List.of(), List.of(made(SPEAR, "common"), made(SWORD, "common")), List.of(SPEAR, SWORD))).isEmpty();
        // What serves the garrison is not counted as stock for sale.
        assertThat(SmithOrders.next(List.of(SWORD), List.of(made(SWORD, "common")), List.of(SPEAR))).contains(SPEAR);
        assertThat(SmithOrders.next(List.of(), List.of(), List.of())).isEmpty();
    }

    @Test
    void the_best_made_weapon_that_serves_is_the_one_handed_out() {
        var held = List.of(made(SWORD, "rusty"), made(SPEAR, "masterwork"), made(SWORD, "tempered"), made(SWORD, "common"));
        assertThat(SmithOrders.serving(SWORD, held).orElseThrow().quality()).isEqualTo("tempered");
        assertThat(SmithOrders.serving(new Arming("axe", "steel", "common"), held)).isEmpty();
    }

    @Test
    void a_better_smith_strikes_faster_and_knows_the_edge() {
        assertThat(SmithOrders.blowTicks(1)).isEqualTo(SmithOrders.NOVICE_BLOW_TICKS);
        assertThat(SmithOrders.blowTicks(5)).isEqualTo(SmithOrders.MASTER_BLOW_TICKS);
        for (int level = 1; level < 5; level++) {
            assertThat(SmithOrders.blowTicks(level + 1)).isLessThan(SmithOrders.blowTicks(level));
        }
        var rules = Forging.DEFAULTS;
        assertThat(rules.edge(SmithOrders.grindPasses(5, rules))).isEqualTo(Forging.Edge.KEEN);
        assertThat(rules.edge(SmithOrders.grindPasses(3, rules))).isEqualTo(Forging.Edge.KEEN);
        assertThat(rules.edge(SmithOrders.grindPasses(1, rules))).isEqualTo(Forging.Edge.DULL);
        // Twelve blows of a master leave the metal red for the tub; a novice's let it go.
        int masters = SmithOrders.TAKE_AT - 12 * SmithOrders.blowTicks(5) * Heat.COOLING;
        int novices = SmithOrders.TAKE_AT - 12 * SmithOrders.blowTicks(1) * Heat.COOLING;
        assertThat(Forging.Quench.at(Heat.band(masters))).isEqualTo(Forging.Quench.RIGHT);
        assertThat(Forging.Quench.at(Heat.band(novices))).isEqualTo(Forging.Quench.TOO_COLD);
        assertThat(Heat.band(SmithOrders.TAKE_AT)).isEqualTo(Heat.Band.RED);
    }

    @Test
    void a_job_costs_the_heads_metal_a_unit_for_fittings_and_charcoal_by_the_metal() {
        assertThat(SmithOrders.cost(2, true, new Material("poor_iron", 0.85, 1, 1, 0))).isEqualTo(new SmithOrders.Cost(3, 1));
        assertThat(SmithOrders.cost(1, false, new Material("wrought_iron", 0.93, 1, 1, 0))).isEqualTo(new SmithOrders.Cost(1, 2));
        assertThat(SmithOrders.cost(2, false, new Material("steel", 1.0, 1, 1, 0)).charcoal()).isGreaterThan(2);
    }
}
