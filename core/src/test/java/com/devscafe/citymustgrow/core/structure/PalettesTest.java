package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PalettesTest {

    private static ResourceId block(String path) {
        return ResourceId.parse("minecraft:" + path);
    }

    @Test
    void a_village_builds_in_wood_then_in_stone_then_in_brick() {
        assertThat(List.of(1, 2, 3, 4, 5, 6).stream().map(Palettes.Tier::of)).containsExactly(Palettes.Tier.WOOD,
                Palettes.Tier.WOOD, Palettes.Tier.STONE, Palettes.Tier.STONE, Palettes.Tier.BRICK, Palettes.Tier.BRICK);

        var wood = Palettes.find(Palettes.forVillage(Landscape.PLAINS, 2)).orElseThrow();
        var stone = Palettes.find(Palettes.forVillage(Landscape.PLAINS, 3)).orElseThrow();
        var brick = Palettes.find(Palettes.forVillage(Landscape.PLAINS, 5)).orElseThrow();

        assertThat(List.of(wood.key(), stone.key(), brick.key())).containsExactly("oak", "oak_stone", "oak_brick");
        assertThat(wood.block(Role.WALL)).isEqualTo(block("oak_planks"));
        assertThat(stone.block(Role.WALL)).isEqualTo(block("cobblestone"));
        assertThat(brick.block(Role.WALL)).isEqualTo(block("bricks"));
        // The roof is never what the walls are: a darker wood over planks, the landscape's wood over stone and brick.
        assertThat(wood.block(Role.ROOF)).isEqualTo(block("spruce_stairs"));
        assertThat(Palettes.WOODS).allMatch(kind -> !Palettes.roofWood(kind).equals(kind));
        assertThat(List.of(stone, brick)).allMatch(palette -> palette.block(Role.ROOF).equals(block("oak_stairs")));
        assertThat(List.of(wood, stone, brick)).noneMatch(palette -> palette.block(Role.BASE).equals(palette.block(Role.WALL)));
    }

    @Test
    void the_base_is_the_landscapes_and_its_kins() {
        assertThat(Palettes.forVillage(Landscape.TAIGA, 1)).isEqualTo("spruce");
        assertThat(Palettes.forVillage(Landscape.SNOWY, 4)).isEqualTo("spruce_stone");
        assertThat(Palettes.forVillage(Landscape.SAVANNA, 6)).isEqualTo("acacia_brick");
        assertThat(Palettes.forVillage(Landscape.DESERT, 1)).isEqualTo("sandstone");
        // Badlands build like the desert and the jungle like the plains: their style swaps the blocks afterwards.
        assertThat(Palettes.forVillage(Landscape.BADLANDS, 3)).isEqualTo("sandstone_stone");
        assertThat(Palettes.forVillage(Landscape.JUNGLE, 2)).isEqualTo("oak");
        for (var landscape : Landscape.values()) {
            for (int level = 1; level <= 6; level++) {
                assertThat(Palettes.find(Palettes.forVillage(landscape, level))).as(landscape + " " + level).isPresent();
            }
        }
    }

    @Test
    void every_palette_reads_from_its_key_and_no_other_does() {
        var keys = new ArrayList<String>();
        for (var base : Palettes.WOODS) {
            for (var tier : Palettes.Tier.values()) {
                keys.add(Palettes.key(base, tier));
            }
        }
        for (var tier : Palettes.Tier.values()) {
            keys.add(Palettes.key(Palettes.SANDSTONE, tier));
        }
        assertThat(keys).doesNotHaveDuplicates().contains("dark_oak", "dark_oak_stone", "sandstone_brick");
        for (var key : keys) {
            assertThat(Palettes.find(key)).as(key).map(Palette::key).contains(key);
        }
        assertThat(Palettes.find("marble")).isEmpty();
        assertThat(Palettes.find("stone")).isEmpty();
        assertThat(Palettes.find("oak_gold")).isEmpty();
        assertThat(Palettes.find("_brick")).isEmpty();
    }

    @Test
    void a_window_runs_across_the_way_it_looks_out_and_a_step_turns_the_way_up() {
        var oak = Palettes.find("oak").orElseThrow();

        assertThat(oak.state(Role.WINDOW, com.devscafe.citymustgrow.core.building.Facing.NORTH))
                .isEqualTo("minecraft:glass_pane[east=true,west=true]");
        assertThat(oak.state(Role.WINDOW, com.devscafe.citymustgrow.core.building.Facing.EAST))
                .isEqualTo("minecraft:glass_pane[north=true,south=true]");
        assertThat(oak.state(Role.STEP, com.devscafe.citymustgrow.core.building.Facing.WEST))
                .isEqualTo("minecraft:oak_stairs[facing=west]");
        assertThat(oak.state(Role.BEAM, com.devscafe.citymustgrow.core.building.Facing.WEST)).isEqualTo("minecraft:oak_log");
    }
}
