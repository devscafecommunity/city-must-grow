package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.building.Placement;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmissionTest {

    private final StructureRecipe recipe = Houses.recipe(7, 9, 2L);
    private final StructurePlan plan = Houses.plan(7, 9, 2L);
    private final Emission emission = Structures.emit(recipe).orElseThrow();

    @Test
    void the_blueprint_is_the_plan_under_the_recipes_id() {
        var blueprint = emission.blueprint();

        assertThat(blueprint.id()).isEqualTo(recipe.id());
        assertThat(List.of(blueprint.width(), blueprint.height(), blueprint.depth()))
                .containsExactly(plan.grid().width(), plan.grid().height(), plan.grid().depth());
        assertThat(blueprint.front()).isEqualTo(plan.front());
        assertThat(Structures.emit(recipe.id()).orElseThrow().blueprint()).isEqualTo(blueprint);
    }

    @Test
    void every_cell_of_the_house_is_one_step_of_the_right_kind() {
        var grid = plan.grid();
        for (var placement : emission.blueprint().placements()) {
            var role = grid.role(placement.x(), placement.y(), placement.z());
            var expected = role == Role.GROUND ? Placement.Kind.FILL : role == Role.CLEAR ? Placement.Kind.AIR
                    : role.detail() ? Placement.Kind.DETAIL : Placement.Kind.SOLID;

            assertThat(role).isNotEqualTo(Role.OUTSIDE);
            assertThat(placement.kind()).as(role.name()).isEqualTo(expected);
            // Only the land made up beside the house places nothing of the palette, and only in the bottom layer.
            if (role == Role.GROUND) {
                assertThat(List.of(placement.state(), placement.y())).containsExactly(Placement.NO_STATE, 0);
            } else {
                assertThat(placement.state()).isBetween(0, emission.states().size() - 1);
            }
        }
        long cells = grid.size() - Houses.cells(grid, Role.OUTSIDE).size();
        assertThat(emission.blueprint().placements()).hasSize((int) cells);
    }

    @Test
    void doors_beds_and_roof_steps_are_written_turned_as_the_game_reads_them() {
        var grid = plan.grid();
        var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
        var bed = plan.anchors(Anchor.Kind.BED).getFirst();
        var wayIn = name(plan.front().rotated(2));
        var toHead = name(bed.facing());
        var roof = Houses.cells(grid, Role.ROOF).getFirst();
        var post = Houses.cells(grid, Role.POST).getFirst();
        var free = Houses.cells(grid, Role.CLEAR).getFirst();

        assertThat(stateAt(door.x(), 1, door.z())).isEqualTo("minecraft:oak_door[facing=" + wayIn + ",half=lower]");
        assertThat(stateAt(door.x(), 2, door.z())).isEqualTo("minecraft:oak_door[facing=" + wayIn + ",half=upper]");
        assertThat(stateAt(bed.x(), 1, bed.z())).isEqualTo("minecraft:white_bed[facing=" + toHead + ",part=foot]");
        assertThat(stateAt(bed.x() + bed.facing().dx(), 1, bed.z() + bed.facing().dz()))
                .isEqualTo("minecraft:white_bed[facing=" + toHead + ",part=head]");
        assertThat(stateAt(roof.x(), roof.y(), roof.z()))
                .isEqualTo("minecraft:spruce_stairs[facing=" + name(grid.facing(roof.x(), roof.y(), roof.z())) + "]");
        assertThat(stateAt(door.x(), 0, door.z())).isEqualTo("minecraft:cobblestone");
        assertThat(stateAt(post.x(), post.y(), post.z())).isEqualTo("minecraft:oak_log");
        assertThat(stateAt(free.x(), free.y(), free.z())).isEqualTo(Palette.AIR);
    }

    private static String name(com.devscafe.citymustgrow.core.building.Facing facing) {
        return facing.name().toLowerCase(java.util.Locale.ROOT);
    }

    @Test
    void the_bill_counts_what_is_built_and_nothing_else() {
        var bill = emission.blueprint().bill();
        var grid = plan.grid();

        assertThat(bill.get(ResourceId.parse("oak_door"))).isEqualTo(2);
        assertThat(bill.get(ResourceId.parse("white_bed"))).isEqualTo(2);
        assertThat(bill.get(ResourceId.parse("torch"))).isEqualTo(1);
        // The frame is all of one wood: the posts, the plate over the walls, the ridge.
        assertThat(bill.get(ResourceId.parse("oak_log"))).isEqualTo(Houses.cells(grid, Role.POST).size()
                + Houses.cells(grid, Role.BEAM).size() + Houses.cells(grid, Role.RIDGE).size());
        // The seats are of the roof's wood.
        assertThat(bill.get(ResourceId.parse("spruce_stairs")))
                .isEqualTo(Houses.cells(grid, Role.ROOF).size() + Houses.cells(grid, Role.SEAT).size());
        assertThat(bill.get(ResourceId.parse("cobblestone")))
                .isEqualTo(Houses.cells(grid, Role.PLINTH).size() + Houses.cells(grid, Role.BASE).size());
        // The stack and the hood over the hearth are of one stone.
        assertThat(bill.get(ResourceId.parse("stone_bricks")))
                .isEqualTo(Houses.cells(grid, Role.CHIMNEY).size() + Houses.cells(grid, Role.HOOD).size());
        assertThat(bill).doesNotContainKey(ResourceId.parse("air"));
        assertThat(bill.values()).allMatch(amount -> amount > 0);
    }

    @Test
    void the_build_order_takes_it_like_any_blueprint() {
        var blueprint = emission.blueprint();

        var steps = BuildOrder.steps(blueprint);

        assertThat(steps).hasSize(blueprint.placements().size() + BuildOrder.FILL_DEPTH * blueprint.width() * blueprint.depth());
        // The body is up before the door, the bed, the light and what furnishes the room go in.
        int firstDetail = firstIndex(steps, Placement.Kind.DETAIL);
        assertThat(steps.subList(firstDetail, steps.size())).allMatch(step -> step.kind() == Placement.Kind.DETAIL);
        long furnishings = blueprint.placements().stream().filter(placement -> placement.kind() == Placement.Kind.DETAIL).count() - 5;
        assertThat(furnishings).isGreaterThanOrEqualTo(3);
        assertThat(steps.subList(firstDetail, steps.size())).hasSize(5 + (int) furnishings);
    }

    private String stateAt(int x, int y, int z) {
        return emission.blueprint().placements().stream()
                .filter(placement -> placement.x() == x && placement.y() == y && placement.z() == z)
                .map(placement -> emission.states().get(placement.state()))
                .findFirst().orElseThrow();
    }

    private static int firstIndex(List<Placement> steps, Placement.Kind kind) {
        for (int i = 0; i < steps.size(); i++) {
            if (steps.get(i).kind() == kind) {
                return i;
            }
        }
        return -1;
    }
}
