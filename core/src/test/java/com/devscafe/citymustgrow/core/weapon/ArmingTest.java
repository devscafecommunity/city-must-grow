package com.devscafe.citymustgrow.core.weapon;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** What a troop asks for as its weapon and the one each soldier gets (decision forja-e-armas, section 7). */
class ArmingTest {

    private static final Armoury ARMOURY = ArmouryTest.ARMOURY;
    private static final Arming SWORD = new Arming("sword", "steel", "common");

    @Test
    void a_soldiers_weapon_is_valid_of_the_kind_asked_and_always_the_same_for_its_seed() {
        for (long seed = -20; seed < 20; seed++) {
            var recipe = SWORD.recipe(ARMOURY, seed).orElseThrow();
            assertThat(ARMOURY.valid(recipe)).isTrue();
            assertThat(SWORD.servedBy(recipe)).isTrue();
            assertThat(recipe.quality()).isEqualTo("common");
            assertThat(recipe.variation()).isEqualTo(seed);
            assertThat(SWORD.recipe(ARMOURY, seed)).contains(recipe);
        }
    }

    @Test
    void two_soldiers_of_one_troop_do_not_all_hold_the_same_parts() {
        var heads = new TreeSet<String>();
        for (long seed = 0; seed < 64; seed++) {
            heads.add(SWORD.recipe(ARMOURY, seed).orElseThrow().partOrNone(Slot.HEAD));
        }
        assertThat(heads).containsExactly("blade", "estoc");
    }

    @Test
    void a_cultures_taste_picks_its_parts_where_a_valid_weapon_has_them() {
        for (long seed = 0; seed < 32; seed++) {
            var recipe = SWORD.recipe(ARMOURY, seed, List.of("estoc", "slab", "heavy_pommel")).orElseThrow();
            assertThat(recipe.partOrNone(Slot.HEAD)).isEqualTo("estoc");
            assertThat(recipe.partOrNone(Slot.POMMEL)).isEqualTo("heavy_pommel");
        }
    }

    @Test
    void what_the_armoury_cannot_make_says_why_and_arms_nobody() {
        assertThat(SWORD.problems(ARMOURY)).isEmpty();
        assertThat(new Arming("flail", "steel", "common").problems(ARMOURY)).containsExactly("no weapon family flail");
        assertThat(new Arming("sword", "mithril", "common").problems(ARMOURY)).containsExactly("no weapon material mithril");
        assertThat(new Arming("sword", "steel", "holy").problems(ARMOURY)).containsExactly("no weapon quality holy");
        assertThat(new Arming("flail", "steel", "common").recipe(ARMOURY, 1)).isEmpty();
        assertThat(Arming.of(SWORD.recipe(ARMOURY, 3).orElseThrow())).isEqualTo(SWORD);
        assertThat(SWORD.servedBy(WeaponRecipe.of("sword", "blade", "cross", "grip", "light_pommel", "iron", "common", "", 0))).isFalse();
    }
}
