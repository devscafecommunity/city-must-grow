package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** The checks checked: a sound house broken on purpose, one way at a time, must be caught. */
class VoxelValidatorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);

    private final StructurePlan house = Houses.plan(7, 9, 2L);
    private final Anchor door = house.anchors(Anchor.Kind.ENTRANCE).getFirst();
    private final Anchor bed = house.anchors(Anchor.Kind.BED).getFirst();

    @Test
    void a_sound_house_has_no_flaw() {
        assertThat(VoxelValidator.check(house, EVERYONE)).isEmpty();
    }

    @Test
    void a_hole_in_a_wall_leaks() {
        var wall = Houses.cells(house.grid(), Role.WALL).getFirst();

        assertThat(kinds(grid -> grid.set(wall.x(), wall.y(), wall.z(), Role.CLEAR))).contains(Flaw.Kind.LEAK);
    }

    @Test
    void a_hole_in_the_roof_leaks() {
        var grid = house.grid();
        var step = Houses.cells(grid, Role.ROOF).stream()
                .filter(cell -> grid.role(cell.x(), 0, cell.z()) == Role.FLOOR).findFirst().orElseThrow();

        assertThat(kinds(broken -> broken.set(step.x(), step.y(), step.z(), Role.CLEAR))).contains(Flaw.Kind.LEAK);
    }

    @Test
    void a_hole_in_the_floor_leaks() {
        int x = door.x() - door.facing().dx();
        int z = door.z() - door.facing().dz();

        assertThat(kinds(grid -> grid.set(x, 0, z, Role.CLEAR))).contains(Flaw.Kind.LEAK);
    }

    @Test
    void a_block_in_the_air_is_not_held() {
        var grid = house.grid();
        int top = grid.height() - 1;
        assertThat(grid.role(0, top - 1, 0)).isEqualTo(Role.OUTSIDE);

        var flaws = VoxelValidator.check(house.with(broken(broken -> broken.set(0, top, 0, Role.WALL))), EVERYONE);

        assertThat(flaws).containsExactly(new Flaw(Flaw.Kind.UNSUPPORTED, 0, top, 0, ""));
    }

    @Test
    void a_bed_with_no_floor_under_it_is_not_held() {
        assertThat(kinds(grid -> grid.set(bed.x(), 0, bed.z(), Role.CLEAR))).contains(Flaw.Kind.UNSUPPORTED);
    }

    @Test
    void a_door_walled_up_from_inside_leaves_no_way_to_the_bed() {
        int x = door.x() - door.facing().dx();
        int z = door.z() - door.facing().dz();

        var kinds = kinds(grid -> {
            grid.set(x, 1, z, Role.WALL);
            grid.set(x, 2, z, Role.WALL);
        });

        assertThat(kinds).contains(Flaw.Kind.NO_PATH);
    }

    @Test
    void a_beam_at_head_height_is_a_low_ceiling() {
        var free = Houses.cells(house.grid(), Role.CLEAR).stream()
                .filter(cell -> cell.y() == 1 && house.grid().role(cell.x(), 0, cell.z()) == Role.FLOOR)
                .findFirst().orElseThrow();

        assertThat(kinds(grid -> grid.set(free.x(), 2, free.z(), Role.WALL))).contains(Flaw.Kind.LOW_CEILING);
    }

    @Test
    void half_a_bed_is_a_broken_bed() {
        int headX = bed.x() + bed.facing().dx();
        int headZ = bed.z() + bed.facing().dz();

        assertThat(kinds(grid -> grid.set(headX, 1, headZ, Role.CLEAR))).contains(Flaw.Kind.BROKEN_BED);
        assertThat(kinds(grid -> grid.set(headX, 1, headZ, Role.BED_HEAD, bed.facing().rotated(1))))
                .contains(Flaw.Kind.BROKEN_BED);
    }

    @Test
    void half_a_door_is_a_broken_door_and_lets_the_weather_in() {
        assertThat(kinds(grid -> grid.set(door.x(), 2, door.z(), Role.CLEAR)))
                .contains(Flaw.Kind.BROKEN_DOOR, Flaw.Kind.LEAK);
    }

    @Test
    void who_cannot_open_a_door_does_not_reach_the_bed() {
        var doorless = new AgentProfile("sheep", 1, 1, 3, false);

        assertThat(VoxelValidator.check(house, List.of(doorless)))
                .containsExactly(new Flaw(Flaw.Kind.NO_PATH, bed.x(), bed.y(), bed.z(), "sheep"));
    }

    @Test
    void a_floor_level_with_the_land_asks_no_step_of_anyone() {
        var shuffler = new AgentProfile("shuffler", 2, 0, 0, true);

        assertThat(VoxelValidator.check(house, List.of(shuffler))).isEmpty();
    }

    @Test
    void a_sill_under_the_door_stops_who_takes_no_step_up() {
        var shuffler = new AgentProfile("shuffler", 2, 0, 0, true);
        var raised = house.with(broken(grid -> {
            grid.set(door.x(), 1, door.z(), Role.WALL);
            grid.set(door.x(), 2, door.z(), Role.DOOR_LOWER, door.facing().rotated(2));
            grid.set(door.x(), 3, door.z(), Role.DOOR_UPPER, door.facing().rotated(2));
        }));

        assertThat(VoxelValidator.check(raised, List.of(shuffler))).extracting(Flaw::kind).contains(Flaw.Kind.NO_PATH);
    }

    @Test
    void who_is_too_tall_for_the_door_does_not_reach_the_bed() {
        var giant = new AgentProfile("giant", 3, 1, 3, true);

        assertThat(VoxelValidator.check(house, List.of(giant))).extracting(Flaw::kind).contains(Flaw.Kind.NO_PATH);
    }

    private Grid broken(Consumer<Grid> damage) {
        var grid = house.grid().copy();
        damage.accept(grid);
        return grid;
    }

    private List<Flaw.Kind> kinds(Consumer<Grid> damage) {
        return VoxelValidator.check(house.with(broken(damage)), EVERYONE).stream().map(Flaw::kind).distinct().toList();
    }

    /**
     * A pen of {@code size} a side: a fence round level ground, with whatever {@code inside} puts in
     * it. Its gap, if any, is in the middle of its front.
     */
    private static StructurePlan pen(int size, boolean gap, java.util.function.Consumer<Grid> inside) {
        var grid = new Grid(size, 3, size);
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                grid.set(x, 0, z, Role.GROUND);
                boolean edge = x == 0 || z == 0 || x == size - 1 || z == size - 1;
                boolean opening = gap && z == 0 && x == size / 2;
                grid.set(x, 1, z, edge && !opening ? Role.RAIL : Role.CLEAR);
                grid.set(x, 2, z, Role.CLEAR);
            }
        }
        inside.accept(grid);
        return new StructurePlan(new StructureRecipe("farm", FarmGenerator.VERSION, size, size, "oak", 1L), grid,
                com.devscafe.citymustgrow.core.building.Facing.NORTH, List.of());
    }

    private static List<Flaw> traps(StructurePlan plan) {
        return VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER)).stream()
                .filter(flaw -> flaw.kind() == Flaw.Kind.TRAPPED).toList();
    }

    @Test
    void a_pen_with_no_gap_shuts_in_whoever_stands_in_it() {
        assertThat(traps(pen(5, false, grid -> { }))).containsExactly(new Flaw(Flaw.Kind.TRAPPED, 1, 1, 1, "villager"));
        assertThat(traps(pen(5, true, grid -> { }))).isEmpty();
    }

    @Test
    void a_channel_no_one_wades_shuts_in_the_side_of_the_field_with_no_gap() {
        // The first fields: a channel from curb to curb, both gaps on the same side of it.
        var split = pen(7, true, grid -> {
            for (int z = 1; z < 6; z++) {
                grid.set(2, 0, z, Role.WATER);
                grid.set(2, 1, z, Role.CLEAR);
            }
        });
        assertThat(traps(split)).containsExactly(new Flaw(Flaw.Kind.TRAPPED, 1, 1, 1, "villager"));
        // Stopped a furrow short of the front, the channel is walked round.
        split.grid().set(2, 0, 1, Role.GROUND);
        assertThat(traps(split)).isEmpty();
    }

    @Test
    void a_hollow_walled_by_ground_two_high_shuts_in_too() {
        // Ground two high round a hollow: one set down in it cannot climb out.
        var grid = new Grid(5, 5, 5);
        for (int z = 0; z < 5; z++) {
            for (int x = 0; x < 5; x++) {
                boolean pit = x >= 1 && x <= 3 && z >= 1 && z <= 3;
                for (int y = 0; y < 3; y++) {
                    grid.set(x, y, z, pit && y > 0 ? Role.CLEAR : Role.GROUND);
                }
                grid.set(x, 3, z, Role.CLEAR);
                grid.set(x, 4, z, Role.CLEAR);
            }
        }
        var plan = new StructurePlan(new StructureRecipe("farm", FarmGenerator.VERSION, 5, 5, "oak", 1L), grid,
                com.devscafe.citymustgrow.core.building.Facing.NORTH, List.of());

        assertThat(traps(plan)).isNotEmpty();
    }

    @Test
    void a_shutter_folded_back_against_its_wall_is_walked_past() {
        // A walk one wide along a wall, out by the gap under a shutter at head height.
        var hemmed = pen(5, true, grid -> {
            for (int x = 1; x < 4; x++) {
                for (int z = 2; z < 4; z++) {
                    grid.set(x, 1, z, Role.WALL);
                    grid.set(x, 2, z, Role.WALL);
                }
            }
            grid.set(2, 2, 1, Role.SHUTTER);
        });

        assertThat(traps(hemmed)).isEmpty();
    }
}
