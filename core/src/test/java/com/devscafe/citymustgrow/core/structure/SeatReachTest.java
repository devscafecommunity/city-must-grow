package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The seat at the grades the village raises it (docs/decisions/integracao-dos-geradores.md,
 * step 2b): whoever comes from the land round its lot walks to its door, through the gates of a
 * forecourt or a curtain once the village has opened them (villagers open no gate), and what goes
 * inside (the bell, the workstations, {@link Indoors}) has a roof over it and room on the floor.
 */
class SeatReachTest {

    private static final List<String> PALETTES = List.of("oak", "spruce_stone", "dark_oak_brick", "acacia_stone",
            "sandstone", "sandstone_brick");

    /** The sizes the shipped data pack asks for, per grade: width from, to, depth from, to. */
    static final int[][] SHIPPED = {{}, {13, 15, 11, 13}, {19, 21, 15, 17}, {25, 27, 23, 24}};

    static void assertWalkedInto(StructurePlan plan, String what) {
        var grid = plan.grid();
        var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
        var seen = new HashSet<Long>();
        var queue = new ArrayDeque<int[]>();
        for (int x = 0; x < grid.width(); x++) {
            for (int z = 0; z < grid.depth(); z++) {
                boolean edge = x == 0 || z == 0 || x == grid.width() - 1 || z == grid.depth() - 1;
                if (edge && passable(grid, x, z) && seen.add(key(x, z))) {
                    queue.add(new int[] {x, z});
                }
            }
        }
        while (!queue.isEmpty()) {
            var at = queue.poll();
            for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = at[0] + step[0];
                int z = at[1] + step[1];
                if (grid.holds(x, 1, z) && passable(grid, x, z) && seen.add(key(x, z))) {
                    queue.add(new int[] {x, z});
                }
            }
        }
        assertThat(seen).as("the door of " + what + " is walked to from its land").contains(key(door.x(), door.z()));
    }

    /** Whoever walks on the ground floor passes here: open air, a door or an opened gate, with headroom. */
    private static boolean passable(Grid grid, int x, int z) {
        var feet = grid.role(x, 1, z).matter();
        var head = grid.role(x, 2, z).matter();
        return (feet == Role.Matter.OPEN || feet == Role.Matter.DOOR) && (head == Role.Matter.OPEN || head == Role.Matter.DOOR);
    }

    private static long key(int x, int z) {
        return (long) x << 32 | (z & 0xffffffffL);
    }

    static void assertRoomInside(StructureRecipe recipe, String what) {
        var plan = HallGeneratorTest.plan(recipe);
        var grid = plan.grid();
        var inside = Structures.indoors(recipe);
        var floor = inside.stream().filter(cell -> cell.y() == 1).toList();
        // The bell, three workstations and the chest beside the bell, with room to walk between them.
        assertThat(floor).as("ground floor inside " + what).hasSizeGreaterThanOrEqualTo(12);
        for (var cell : inside) {
            boolean roofed = false;
            for (int y = cell.y() + 1; y < grid.height() && !roofed; y++) {
                roofed = grid.role(cell.x(), y, cell.z()).matter() == Role.Matter.SOLID;
            }
            assertThat(roofed).as(cell + " inside " + what + " has a roof over it").isTrue();
        }
    }

    @Test
    void every_grade_the_village_raises_is_walked_into_and_has_room_inside() {
        int checked = 0;
        for (int grade = 1; grade < SHIPPED.length; grade++) {
            var sizes = SHIPPED[grade];
            for (int width = sizes[0]; width <= sizes[1]; width++) {
                for (int depth = sizes[2]; depth <= sizes[3]; depth++) {
                    for (var palette : PALETTES) {
                        for (long seed = 0; seed < 3; seed++) {
                            var recipe = HallGeneratorTest.recipe(width, depth, grade, 0, palette, seed);
                            assertWalkedInto(HallGeneratorTest.plan(recipe), recipe.id().toString());
                            assertRoomInside(recipe, recipe.id().toString());
                            checked++;
                        }
                    }
                }
            }
        }
        assertThat(checked).isEqualTo((9 + 9 + 6) * PALETTES.size() * 3);
    }

    @Test
    void the_courtyard_of_a_castle_is_not_inside_and_its_gates_are_the_way_in() {
        for (long seed = 0; seed < 6; seed++) {
            var recipe = HallGeneratorTest.recipe(25, 23, 3, 0, "spruce_stone", seed);
            var plan = HallGeneratorTest.plan(recipe);
            var grid = plan.grid();
            var gates = Houses.cells(grid, Role.GATE);
            assertThat(gates).isNotEmpty();
            // With its gates shut a villager stays out: only the village opening them lets it reach the keep.
            var shut = new Grid(grid.width(), grid.height(), grid.depth());
            for (int x = 0; x < grid.width(); x++) {
                for (int y = 0; y < grid.height(); y++) {
                    for (int z = 0; z < grid.depth(); z++) {
                        var role = grid.role(x, y, z);
                        shut.set(x, y, z, role == Role.GATE ? Role.WALL : role, grid.facing(x, y, z));
                    }
                }
            }
            var closed = new StructurePlan(recipe, shut, plan.front(), plan.anchors());
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> assertWalkedInto(closed, "a shut castle"))
                    .isInstanceOf(AssertionError.class);
            // The courtyard, open to the sky, is no place for the bell: inside is only under a roof.
            var inside = Structures.indoors(recipe);
            var gate = gates.getFirst();
            int yardX = gate.x() - plan.front().dx() * 6;
            int yardZ = gate.z() - plan.front().dz() * 6;
            assertThat(grid.role(yardX, 1, yardZ).matter()).isEqualTo(Role.Matter.OPEN);
            assertThat(inside).noneMatch(cell -> cell.x() == yardX && cell.z() == yardZ);
        }
    }
}
