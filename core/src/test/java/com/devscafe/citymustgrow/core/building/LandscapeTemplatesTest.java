package com.devscafe.citymustgrow.core.building;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.rules.RuleParser;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** R2.13: a landscape without templates of its own borrows its kin's before the fallback. */
class LandscapeTemplatesTest {

    private static final ResourceId DESERT_HOUSE = ResourceId.parse("village/desert/houses/desert_small_house_1");
    private static final ResourceId PLAINS_HOUSE = ResourceId.parse("village/plains/houses/plains_small_house_1");
    private static final ResourceId JUNGLE_HUT = ResourceId.parse("mypack:jungle_hut");
    private static final ResourceId ANY = ResourceId.parse("citymustgrow:hut");
    private static final BuildingType HOUSE = new BuildingType(ResourceId.parse("citymustgrow:house"), 30,
            RuleParser.condition("free_homes < 2"), Map.of(Landscape.DESERT, List.of(DESERT_HOUSE),
                    Landscape.PLAINS, List.of(PLAINS_HOUSE), Landscape.JUNGLE, List.of(JUNGLE_HUT)), List.of(ANY));

    @Test
    void badlands_build_like_the_desert_and_cherry_groves_like_the_plains() {
        assertThat(HOUSE.templatesFor(Landscape.BADLANDS)).containsExactly(DESERT_HOUSE);
        assertThat(HOUSE.templatesFor(Landscape.CHERRY)).containsExactly(PLAINS_HOUSE);
    }

    @Test
    void a_landscape_with_its_own_templates_keeps_them() {
        assertThat(HOUSE.templatesFor(Landscape.JUNGLE)).containsExactly(JUNGLE_HUT);
        assertThat(HOUSE.templatesFor(Landscape.DESERT)).containsExactly(DESERT_HOUSE);
    }

    @Test
    void without_its_kin_the_fallback_is_used() {
        var plainsless = new BuildingType(ResourceId.parse("citymustgrow:farm"), 10, RuleParser.condition("food_days < 3"),
                Map.of(), List.of(ANY));

        assertThat(plainsless.templatesFor(Landscape.CHERRY)).containsExactly(ANY);
        assertThat(Landscape.SNOWY.kin()).isEqualTo(Landscape.SNOWY);
    }
}
