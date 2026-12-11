package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IndoorsTest {

    private static StructurePlan hall(int width, int depth, long seed) {
        var recipe = new StructureRecipe(HallGenerator.TYPE, HallGenerator.VERSION, width, depth, 1, 0, Palettes.DEFAULT, seed);
        return ((Outcome.Built) Structures.generate(recipe)).plan();
    }

    @Test
    void a_hall_closes_in_the_air_behind_its_door_and_nothing_out_on_its_lot() {
        for (long seed = 0; seed < 6; seed++) {
            var plan = hall(13 + (int) (seed % 3), 11 + (int) (seed % 2), seed);
            var grid = plan.grid();
            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
            var inside = Indoors.of(plan);
            String what = plan.recipe().id().toString();

            assertThat(inside).as(what).contains(new Indoors.Cell(door.x() - door.facing().dx(), 1, door.z() - door.facing().dz()));
            assertThat(inside).as(what).doesNotContain(new Indoors.Cell(door.x(), 1, door.z()),
                    new Indoors.Cell(door.x() + door.facing().dx(), 1, door.z() + door.facing().dz()));
            // Nothing out of doors: never the lot's edge, and only air the walls close in.
            assertThat(inside).as(what).allMatch(cell -> cell.x() > 0 && cell.z() > 0 && cell.x() < grid.width() - 1
                    && cell.z() < grid.depth() - 1 && cell.y() > 0 && cell.y() < grid.height() - 1);
            assertThat(inside).as(what).allMatch(cell -> grid.role(cell.x(), cell.y(), cell.z()).matter() != Role.Matter.SOLID);
            // Its lights are inside it, and its upstairs too: there is air above the ground floor's head.
            assertThat(plan.anchors(Anchor.Kind.LIGHT)).as(what)
                    .allMatch(light -> inside.contains(new Indoors.Cell(light.x(), light.y(), light.z())));
            assertThat(inside).as(what).anyMatch(cell -> cell.y() > 3);
        }
    }

    @Test
    void the_inside_is_remembered_with_the_recipe() {
        var recipe = hall(13, 11, 4L).recipe();

        assertThat(Structures.indoors(recipe)).isEqualTo(Indoors.of(hall(13, 11, 4L)));
        assertThat(Structures.indoors(new StructureRecipe(HallGenerator.TYPE, HallGenerator.VERSION, 5, 5, 1, 0,
                Palettes.DEFAULT, 4L))).isEmpty();
    }
}
