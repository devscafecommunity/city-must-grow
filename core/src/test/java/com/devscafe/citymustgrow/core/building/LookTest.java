package com.devscafe.citymustgrow.core.building;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class LookTest {

    private static final ResourceId TEMPLATE = ResourceId.parse("village/plains/houses/plains_small_house_1");
    private static final ResourceId COBBLE = ResourceId.parse("cobblestone");
    private static final ResourceId MOSSY = ResourceId.parse("mossy_cobblestone");
    private static final Style JUNGLE = new Style(ResourceId.parse("citymustgrow:jungle"), Set.of(Landscape.JUNGLE),
            Map.of(ResourceId.parse("oak_planks"), ResourceId.parse("jungle_planks")),
            Map.of(COBBLE, Map.of(COBBLE, 3, MOSSY, 1)), true);

    private static Village village(long bits) {
        return Village.found(new VillageId(new UUID(bits, bits * 31)), VillageSite.at(Position.ORIGIN, Landscape.JUNGLE),
                "Selva", 1L, 0L);
    }

    @Test
    void a_dressed_template_keeps_its_look_in_its_id_and_reads_back() {
        var look = Look.of(village(3), Optional.of(JUNGLE));

        var dressed = look.on(TEMPLATE);

        assertThat(dressed.namespace()).isEqualTo("minecraft");
        assertThat(Look.template(dressed)).isEqualTo(TEMPLATE);
        assertThat(Look.read(dressed)).contains(look);
        assertThat(look.on(dressed)).isEqualTo(dressed); // dressing again does not stack
        assertThat(Look.read(TEMPLATE)).isEmpty();
        assertThat(Look.template(TEMPLATE)).isEqualTo(TEMPLATE);
    }

    @Test
    void each_village_has_one_colour_for_life_and_villages_differ() {
        assertThat(Look.colourOf(village(3))).isEqualTo(Look.colourOf(village(3)));
        assertThat(IntStream.range(0, 40).mapToObj(i -> Look.colourOf(village(i))).distinct().count()).isGreaterThan(8);
    }

    @Test
    void beds_wool_carpets_and_banners_take_the_village_colour() {
        var look = new Look(Look.NO_STYLE, "lime");

        assertThat(look.dress(ResourceId.parse("red_bed"), 0, 0, 0, Optional.empty())).isEqualTo(ResourceId.parse("lime_bed"));
        assertThat(look.dress(ResourceId.parse("light_gray_carpet"), 0, 0, 0, Optional.empty()))
                .isEqualTo(ResourceId.parse("lime_carpet"));
        assertThat(look.dress(ResourceId.parse("white_wall_banner"), 0, 0, 0, Optional.empty()))
                .isEqualTo(ResourceId.parse("lime_wall_banner"));
        assertThat(look.dress(ResourceId.parse("red_terracotta"), 0, 0, 0, Optional.empty()))
                .isEqualTo(ResourceId.parse("red_terracotta"));
    }

    @Test
    void the_style_swaps_blocks_and_mixes_in_random_ones_the_same_way_each_time() {
        var look = new Look(JUNGLE.id(), "red");

        assertThat(look.dress(ResourceId.parse("oak_planks"), 1, 2, 3, Optional.of(JUNGLE)))
                .isEqualTo(ResourceId.parse("jungle_planks"));
        var stones = IntStream.range(0, 400).mapToObj(i -> look.dress(COBBLE, i % 20, i / 20, 0, Optional.of(JUNGLE))).toList();
        long mossy = stones.stream().filter(MOSSY::equals).count();
        assertThat(mossy).isBetween(60L, 140L); // about a quarter
        assertThat(IntStream.range(0, 400).mapToObj(i -> look.dress(COBBLE, i % 20, i / 20, 0, Optional.of(JUNGLE))).toList())
                .isEqualTo(stones);
    }

    @Test
    void only_dye_colours_make_a_look() {
        assertThatThrownBy(() -> new Look(Look.NO_STYLE, "mauve")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Style(ResourceId.parse("citymustgrow:bad"), Set.of(), Map.of(),
                Map.of(COBBLE, Map.of(MOSSY, -1)), false)).isInstanceOf(IllegalArgumentException.class);
    }
}
