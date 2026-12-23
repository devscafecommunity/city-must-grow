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
    void the_armoury_wants_a_weapon_brought_to_it_while_a_need_is_unserved_or_the_stock_is_short() {
        // It serves a soldier's need nothing held serves, however full the stock.
        assertThat(SmithOrders.wants(List.of(SWORD), List.of(made(SPEAR, "common"), made(SPEAR, "common")), made(SWORD, "common"))).isTrue();
        // The need is served already and two are left over: no use for a third.
        assertThat(SmithOrders.wants(List.of(SWORD), List.of(made(SWORD, "common"), made(SPEAR, "common"), made(SPEAR, "common")),
                made(SWORD, "tempered"))).isFalse();
        // A need it does not serve does not make room for it.
        assertThat(SmithOrders.wants(List.of(SWORD), List.of(made(SPEAR, "common"), made(SPEAR, "common")), made(SPEAR, "common"))).isFalse();
        // With no garrison asking, the stock for sale takes anything until it is full.
        assertThat(SmithOrders.wants(List.of(), List.of(), made(SPEAR, "common"))).isTrue();
        assertThat(SmithOrders.wants(List.of(), List.of(made(SPEAR, "common")), made(SWORD, "common"))).isTrue();
        assertThat(SmithOrders.wants(List.of(), List.of(made(SPEAR, "common"), made(SWORD, "common")), made(SWORD, "common"))).isFalse();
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

    @Test
    void a_smiths_level_is_in_the_record_of_its_work_and_a_master_makes_the_better_weapon() {
        for (int level = 1; level < 5; level++) {
            assertThat(SmithOrders.takeAt(level + 1)).isGreaterThan(SmithOrders.takeAt(level));
            assertThat(SmithOrders.coldBlows(level + 1)).isLessThanOrEqualTo(SmithOrders.coldBlows(level));
        }
        assertThat(SmithOrders.takeAt(5)).isEqualTo(SmithOrders.TAKE_AT);
        assertThat(Heat.band(SmithOrders.takeAt(1))).isEqualTo(Heat.Band.RED);
        assertThat(SmithOrders.coldBlows(1)).isEqualTo(2).isLessThan(Forging.CRACKING_FLAWS);
        assertThat(SmithOrders.coldBlows(3)).isZero();
        assertThat(SmithOrders.reheatsForTheQuench(2)).isFalse();
        assertThat(SmithOrders.reheatsForTheQuench(3)).isTrue();

        var rules = Forging.DEFAULTS;
        for (var metal : List.of(new Material("wrought_iron", 0.93, 1, 1, 0), new Material("steel", 1.0, 1, 1, 0))) {
            // What each does at the stations: a spearhead of six blows.
            var masters = new Forging.Work(6, 0, Forging.Quench.RIGHT, SmithOrders.grindPasses(5, rules));
            var novices = new Forging.Work(6, SmithOrders.coldBlows(1), Forging.Quench.TOO_COLD, SmithOrders.grindPasses(1, rules));
            String master = Forging.assembled(java.util.Map.of(Slot.HEAD, rules.quality(masters, metal, true), Slot.GRIP, SmithOrders.fittings(5)));
            String novice = Forging.assembled(java.util.Map.of(Slot.HEAD, rules.quality(novices, metal, true), Slot.GRIP, SmithOrders.fittings(1)));
            assertThat(Forging.LADDER.indexOf(master)).as(metal.id()).isGreaterThan(Forging.LADDER.indexOf(novice));
            assertThat(novice).as(metal.id()).isEqualTo("common");
            // Even a novice lucky at the tub makes no more than a common weapon.
            var lucky = new Forging.Work(6, SmithOrders.coldBlows(1), Forging.Quench.RIGHT, SmithOrders.grindPasses(1, rules));
            assertThat(Forging.assembled(java.util.Map.of(Slot.HEAD, rules.quality(lucky, metal, true), Slot.GRIP, "common")))
                    .as(metal.id()).isEqualTo("common");
        }
        var iron = new Material("wrought_iron", 0.93, 1, 1, 0);
        var perfect = new Forging.Work(6, 0, Forging.Quench.RIGHT, 8);
        // Why a master's level is in the fittings too: a faultless head with a common shaft is rounded down to common.
        assertThat(rules.quality(perfect, iron, true)).isEqualTo("balanced");
        assertThat(Forging.assembled(java.util.Map.of(Slot.HEAD, "balanced", Slot.GRIP, "common"))).isEqualTo("common");
        assertThat(Forging.assembled(java.util.Map.of(Slot.HEAD, "balanced", Slot.GRIP, SmithOrders.fittings(5)))).isEqualTo("balanced");
        assertThat(Forging.assembled(java.util.Map.of(Slot.HEAD, "tempered", Slot.GUARD, "tempered", Slot.GRIP, "tempered", Slot.POMMEL,
                SmithOrders.fittings(5)))).isEqualTo("tempered");
    }
}
