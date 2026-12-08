package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Look;
import org.junit.jupiter.api.Test;

class StructureRecipeTest {

    @Test
    void a_recipe_is_its_blueprints_id_and_reads_back_from_it() {
        var recipe = new StructureRecipe("house", 1, 7, 9, "dark_oak", 0xC0FFEE00C0FFEEL);

        var id = recipe.id();

        assertThat(id).isEqualTo(ResourceId.parse("citymustgrow:generated/house/v1/7x9/dark_oak/00c0ffee00c0ffee"));
        assertThat(StructureRecipe.read(id)).contains(recipe);
    }

    @Test
    void every_seed_reads_back_negative_ones_too() {
        for (long seed : new long[] {0L, 1L, -1L, Long.MIN_VALUE, Long.MAX_VALUE, 0x8000_0000L}) {
            var recipe = new StructureRecipe("house", 3, 15, 5, "oak", seed);

            assertThat(StructureRecipe.read(recipe.id())).contains(recipe);
        }
    }

    @Test
    void a_dressed_generated_id_still_holds_its_recipe() {
        var recipe = new StructureRecipe("house", 1, 7, 9, "oak", 5L);
        var dressed = new Look(Look.NO_STYLE, "red").on(recipe.id());

        assertThat(dressed).isNotEqualTo(recipe.id());
        assertThat(StructureRecipe.read(Look.template(dressed))).contains(recipe);
        assertThat(Look.read(dressed)).contains(new Look(Look.NO_STYLE, "red"));
    }

    @Test
    void any_other_id_is_no_recipe() {
        for (var other : new String[] {
                "minecraft:village/plains/houses/plains_small_house_1",
                "minecraft:generated/house/v1/7x9/oak/0000000000000005",
                "citymustgrow:generated/house/v1/7x9/oak",
                "citymustgrow:generated/house/1/7x9/oak/0000000000000005",
                "citymustgrow:generated/house/v0/7x9/oak/0000000000000005",
                "citymustgrow:generated/house/vx/7x9/oak/0000000000000005",
                "citymustgrow:generated/house/v1/7by9/oak/0000000000000005",
                "citymustgrow:generated/house/v1/0x9/oak/0000000000000005",
                "citymustgrow:generated/house/v1/7x9/oak/5",
                "citymustgrow:generated/house/v1/7x9/oak/000000000000000g",
                "citymustgrow:generated/house/v1/7x9/oak/0000000000000005/more",
                "citymustgrow:built/house/v1/7x9/oak/0000000000000005"}) {
            assertThat(StructureRecipe.read(ResourceId.parse(other))).as(other).isEmpty();
        }
    }

    @Test
    void a_recipe_that_would_not_make_an_id_is_refused() {
        assertThatThrownBy(() -> new StructureRecipe("house", 1, 7, 9, "Oak", 1L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StructureRecipe("big/house", 1, 7, 9, "oak", 1L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StructureRecipe("house", 0, 7, 9, "oak", 1L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StructureRecipe("house", 1, 0, 9, "oak", 1L)).isInstanceOf(IllegalArgumentException.class);
    }
}
