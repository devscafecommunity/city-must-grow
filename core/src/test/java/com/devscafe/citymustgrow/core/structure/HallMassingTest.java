package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.structure.HallMassing.Composition;
import com.devscafe.citymustgrow.core.structure.HallMassing.Rect;
import com.devscafe.citymustgrow.core.structure.HallMassing.Roof;
import com.devscafe.citymustgrow.core.structure.HallMassing.Skin;
import com.devscafe.citymustgrow.core.structure.HallMassing.Volume;
import java.util.List;
import org.junit.jupiter.api.Test;

class HallMassingTest {

    @Test
    void a_rectangle_knows_its_edge_its_corners_and_its_ring() {
        var rect = new Rect(2, 3, 6, 5);

        assertThat(rect.width()).isEqualTo(5);
        assertThat(rect.depth()).isEqualTo(3);
        assertThat(rect.within(4, 4)).isTrue();
        assertThat(rect.onEdge(2, 4)).isTrue();
        assertThat(rect.isCorner(6, 5)).isTrue();
        assertThat(rect.outward(4, 3)).isEqualTo(Facing.NORTH);
        assertThat(rect.outward(6, 4)).isEqualTo(Facing.EAST);
        assertThat(rect.ring()).hasSize(2 * (5 + 3) - 4);
        assertThat(rect.grown(1)).isEqualTo(new Rect(1, 2, 7, 6));
        assertThat(Rect.centred(11, 5, 0, 3)).isEqualTo(new Rect(3, 0, 7, 2));
        assertThat(new Rect(1, 1, 1, 1).ring()).hasSize(1);
        assertThatThrownBy(() -> new Rect(3, 0, 2, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void a_gable_roof_overhangs_rises_to_its_ridge_and_faces_up() {
        var volume = Volume.plain(new Rect(1, 1, 7, 5), 4, Roof.GABLE_X, 1, 1, Skin.TIMBER, false);

        // The eaves one below the walls' top beside them, the wall's line one over it, then a level a cell.
        assertThat(volume.surface(3, 0)).isEqualTo(4);
        assertThat(volume.surface(3, 1)).isEqualTo(5);
        assertThat(volume.surface(3, 2)).isEqualTo(6);
        assertThat(volume.isRidge(3, 3)).isTrue();
        assertThat(volume.surface(3, 3)).isEqualTo(volume.surface(3, 2));
        assertThat(volume.up(3, 1)).isEqualTo(Facing.SOUTH);
        assertThat(volume.up(3, 5)).isEqualTo(Facing.NORTH);
        assertThat(volume.surface(9, 3)).isEqualTo(Integer.MIN_VALUE);
        assertThat(volume.peak()).isEqualTo(6);
        assertThat(volume.roofRole(3, 3)).isEqualTo(Role.RIDGE);
        assertThat(volume.roofRole(3, 2)).isEqualTo(Role.ROOF);
    }

    @Test
    void a_steep_spire_rises_two_a_cell_over_its_eaves() {
        var volume = Volume.plain(new Rect(1, 1, 5, 5), 6, Roof.HIP, 2, 1, Skin.STONE, true);

        assertThat(volume.surface(0, 3)).isEqualTo(6);
        assertThat(volume.surface(1, 3)).isEqualTo(7);
        assertThat(volume.surface(2, 3)).isEqualTo(9);
        assertThat(volume.isRidge(3, 3)).isTrue();
        assertThat(volume.surface(3, 3)).isEqualTo(10);
        assertThat(volume.up(2, 3)).isEqualTo(Facing.EAST);
        assertThat(volume.up(4, 3)).isEqualTo(Facing.WEST);
    }

    @Test
    void a_jetty_needs_a_band_and_stands_over_or_beyond_the_walls_below() {
        var base = new Rect(2, 2, 6, 6);

        assertThatThrownBy(() -> new Volume(base, base.grown(1), 0, 6, Roof.HIP, 1, 1, Skin.MANOR, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Volume(base, base.grown(-1), 4, 6, Roof.HIP, 1, 1, Skin.MANOR, false))
                .isInstanceOf(IllegalArgumentException.class);
        var manor = new Volume(base, base.grown(1), 4, 7, Roof.HIP, 1, 1, Skin.MANOR, false);
        assertThat(manor.shell(2, 2, 3)).isEqualTo(Role.MASONRY);
        assertThat(manor.shell(2, 1, 2)).isEqualTo(Role.DRESSED);
        assertThat(manor.shell(1, 4, 3)).isEqualTo(Role.BEAM);
        assertThat(manor.shell(1, 5, 1)).isEqualTo(Role.POST);
        assertThat(manor.shell(1, 7, 2)).isEqualTo(Role.BEAM);
        assertThat(manor.inside(1, 4, 3)).isFalse();
        assertThat(manor.inside(3, 4, 3)).isTrue();
        assertThat(manor.holds(1, 5, 3)).isTrue();
        assertThat(manor.holds(1, 3, 3)).isFalse();
    }

    @Test
    void a_volume_beyond_its_grid_is_refused() {
        var composition = new Composition(10, 10, 12);

        assertThatThrownBy(() -> composition.add(Volume.plain(new Rect(0, 1, 5, 5), 4, Roof.GABLE_X, 1, 1, Skin.TIMBER,
                false))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> composition.add(Volume.plain(new Rect(1, 1, 8, 8), 9, Roof.HIP, 2, 1, Skin.STONE,
                false))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void joined_volumes_share_their_room_and_their_roofs_meet_without_a_wall_between() {
        var composition = new Composition(15, 13, 16);
        var hall = composition.add(Volume.plain(new Rect(1, 1, 13, 7), 4, Roof.GABLE_X, 1, 1, Skin.TIMBER, false));
        var wing = composition.add(Volume.plain(new Rect(5, 4, 9, 10), 4, Roof.GABLE_Z, 1, 1, Skin.TIMBER, false));
        var grid = composition.draw();

        // The hall's front wall gives way where the wing's room runs into it.
        assertThat(composition.isRoom(7, 2, 7)).isTrue();
        assertThat(grid.role(7, 2, 7)).isEqualTo(Role.CLEAR);
        assertThat(composition.owner(3, 2, 7)).isEqualTo(hall);
        assertThat(grid.role(5, 2, 9)).isEqualTo(Role.WALL);
        assertThat(composition.owner(5, 2, 9)).isEqualTo(wing);
        assertThat(grid.role(7, 0, 7)).isEqualTo(Role.FLOOR);
        assertThat(grid.role(0, 0, 0)).isEqualTo(Role.GROUND);
        // The room seen from the wing's front does not reach the open air.
        var door = new Anchor(Anchor.Kind.ENTRANCE, 7, 1, 10, Facing.SOUTH);
        grid.set(7, 1, 10, Role.DOOR_LOWER, Facing.NORTH);
        grid.set(7, 2, 10, Role.DOOR_UPPER, Facing.NORTH);
        var plan = new StructurePlan(new StructureRecipe("hall", 1, 15, 13, "oak", 1L), grid, Facing.SOUTH, List.of(door));
        assertThat(VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER))).isEmpty();
    }

    @Test
    void a_passage_carved_through_a_volume_is_lined_with_its_stone() {
        var composition = new Composition(9, 9, 12);
        var gatehouse = composition.add(Volume.plain(new Rect(1, 1, 7, 7), 6, Roof.FLAT, 1, 0, Skin.STONE, true));
        composition.carve(3, 1, 1, 5, 3, 7);
        var grid = composition.draw();

        assertThat(grid.role(4, 2, 4)).isEqualTo(Role.OUTSIDE);
        assertThat(grid.role(4, 0, 4)).isEqualTo(Role.PAVING);
        // The rooms beside and over the passage are closed off from it.
        assertThat(grid.role(2, 2, 4)).isEqualTo(Role.MASONRY);
        assertThat(grid.role(4, 4, 4)).isEqualTo(Role.MASONRY);
        assertThat(composition.isRoom(4, 5, 4)).isTrue();
        assertThat(grid.role(4, 7, 4)).isEqualTo(Role.MASONRY_SLAB);
        composition.crenellate(gatehouse, true);
        assertThat(grid.role(0, 6, 3)).isEqualTo(Role.CORBEL);
        assertThat(grid.role(0, 7, 3)).isEqualTo(Role.MASONRY);
        assertThat(grid.role(0, 9, 0)).isEqualTo(Role.PARAPET);
        assertThat(composition.air(4, 9, 4)).isTrue();
        assertThat(composition.put(4, 7, 4, Role.LANTERN)).isFalse();
    }

    @Test
    void a_steep_roof_is_solid_under_each_step_down_to_the_one_below() {
        var composition = new Composition(9, 9, 16);
        var tower = composition.add(Volume.plain(new Rect(2, 2, 6, 6), 6, Roof.HIP, 2, 1, Skin.STONE, true));
        var grid = composition.draw();
        composition.eaveCorbels(tower);
        composition.finial(tower);

        assertThat(grid.role(3, 9, 4)).isEqualTo(Role.ROOF);
        assertThat(grid.role(3, 8, 4)).isEqualTo(Role.SHINGLE);
        assertThat(grid.role(3, 7, 4)).isEqualTo(Role.SHINGLE);
        assertThat(grid.role(4, 10, 4)).isEqualTo(Role.RIDGE);
        assertThat(grid.role(4, 11, 4)).isEqualTo(Role.PARAPET);
        assertThat(grid.role(1, 5, 4)).isEqualTo(Role.CORBEL);
        assertThat(grid.facing(1, 5, 4)).isEqualTo(Facing.EAST);
        assertThat(composition.cropped().height()).isEqualTo(13);
    }
}
