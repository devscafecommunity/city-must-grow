package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Landscape;
import org.junit.jupiter.api.Test;

class FoundingHallTest {

    private static final Landscape[] VILLAGE_LANDSCAPES = {Landscape.PLAINS, Landscape.DESERT, Landscape.SAVANNA,
        Landscape.TAIGA, Landscape.SNOWY};

    @Test
    void every_landscape_a_vanilla_village_stands_in_gets_a_hall_with_a_bell_and_a_bed_for_each_founder() {
        for (var landscape : VILLAGE_LANDSCAPES) {
            var designs = FoundingHall.designs(landscape);
            assertThat(designs).as("the halls of %s", landscape).hasSizeGreaterThanOrEqualTo(FoundingHall.DESIGNS / 2);
            for (var recipe : designs) {
                assertThat(recipe.width()).isBetween(FoundingHall.MIN_WIDTH, FoundingHall.MAX_WIDTH);
                assertThat(recipe.depth()).isBetween(FoundingHall.MIN_DEPTH, FoundingHall.MAX_DEPTH);
                var built = (Outcome.Built) Structures.generate(recipe);
                assertThat(built.plan().anchors(Anchor.Kind.BED)).hasSize(FoundingHall.BEDS);
                var bell = FoundingHall.bell(built.plan());
                assertThat(bell).as("a bell in %s", recipe).isPresent();
                var role = built.plan().grid().role(bell.get().x(), bell.get().y(), bell.get().z());
                assertThat(role).isIn(Role.BELL, Role.CLEAR);
            }
        }
        for (long seed = -20; seed < 20; seed++) {
            assertThat(FoundingHall.recipe(Landscape.PLAINS, seed)).as("seed %s", seed).isPresent();
        }
    }

    @Test
    void the_hall_is_built_in_its_landscape_s_wood_and_the_same_seed_gives_the_same_hall() {
        assertThat(FoundingHall.recipe(Landscape.DESERT, 7).orElseThrow().palette()).startsWith("sandstone");
        assertThat(FoundingHall.recipe(Landscape.SNOWY, 7).orElseThrow().palette()).startsWith("spruce");
        assertThat(FoundingHall.recipe(Landscape.SAVANNA, 7).orElseThrow().palette()).startsWith("acacia");
        assertThat(FoundingHall.recipe(Landscape.PLAINS, 7)).isEqualTo(FoundingHall.recipe(Landscape.PLAINS, 7));
    }
}
