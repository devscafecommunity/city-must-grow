package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The craftsmen's workshops: families of them, each in grades; a house and a work yard before its
 * door, drawn the family's way, with a workstation more at each grade.
 */
class WorkshopGeneratorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final List<String> PALETTES = List.of("oak", "spruce_stone", "birch_brick", "acacia", "sandstone",
            "sandstone_stone");
    private static final int SEEDS = 3;
    /** The widths the shipped workshops are asked for; their depths are a house's and the yard. */
    private static final int NARROWEST = 9;
    private static final int WIDEST = 11;

    private static Outcome generate(Workshop kind, int grade, int width, int depth, String palette, long seed) {
        return Structures.generate(new StructureRecipe(kind.type(), WorkshopGenerator.VERSION, width, depth, grade, 1, palette, seed));
    }

    private static int yard(Workshop kind) {
        return new WorkshopGenerator(kind).yard(1);
    }

    @Test
    void every_family_has_a_generator_of_its_own_and_a_workstation_more_at_each_grade() {
        for (var kind : Workshop.values()) {
            assertThat(Structures.generator(kind.type())).as(kind.type()).isPresent();
            assertThat(kind.grades()).as(kind.type()).isGreaterThanOrEqualTo(2);
            for (int grade = 1; grade <= kind.grades(); grade++) {
                assertThat(kind.stations(grade)).as(kind + " " + grade).hasSize(grade);
            }
        }
        assertThat(Workshop.ofType("forge")).contains(Workshop.FORGE);
        assertThat(Workshop.ofType("house")).isEmpty();
    }

    @Test
    void a_workshop_of_any_grade_is_a_sound_house_with_its_workstations_and_a_fenced_yard_before_its_door() {
        for (var kind : Workshop.values()) {
            int built = 0;
            int asked = 0;
            for (int width = NARROWEST; width <= WIDEST; width++) {
                for (int depth = 7 + yard(kind); depth <= 9 + yard(kind); depth++) {
                    for (var palette : PALETTES) {
                        for (long seed = 0; seed < SEEDS; seed++) {
                            for (int grade = 1; grade <= kind.grades(); grade++) {
                                asked++;
                                if (!(generate(kind, grade, width, depth, palette, seed) instanceof Outcome.Built found)) {
                                    continue;
                                }
                                built++;
                                var what = kind + " grade " + grade + " " + width + "x" + depth + " " + palette + " seed " + seed;
                                check(found.plan(), kind, grade, what);
                            }
                        }
                    }
                }
            }
            // Most lots give a workshop: a village asks for one of these sizes and tries three seeds.
            assertThat(built).as(kind + ": " + built + " of " + asked).isGreaterThan(asked * 3 / 4);
        }
    }

    private static void check(StructurePlan plan, Workshop kind, int grade, String what) {
        var grid = plan.grid();
        assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
        // Its workstations, one for each grade, each a job site where it stands.
        var anchors = plan.anchors(Anchor.Kind.WORKSTATION);
        var stations = new ArrayList<Role>();
        for (var anchor : anchors) {
            stations.add(grid.role(anchor.x(), anchor.y(), anchor.z()));
        }
        assertThat(stations).as(what).containsExactlyInAnyOrderElementsOf(kind.stations(grade));
        assertThat(plan.anchors(Anchor.Kind.BED)).as(what).hasSize(1);
        // The door looks into the yard, and the yard's fence opens in front of it.
        var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
        assertThat(door.facing()).as(what).isEqualTo(plan.front());
        int edgeX = plan.front() == Facing.WEST ? 0 : plan.front() == Facing.EAST ? grid.width() - 1 : door.x();
        int edgeZ = plan.front() == Facing.NORTH ? 0 : plan.front() == Facing.SOUTH ? grid.depth() - 1 : door.z();
        assertThat(grid.role(edgeX, 1, edgeZ)).as(what + " the way in").isEqualTo(Role.CLEAR);
        assertThat(grid.role(edgeX, 0, edgeZ)).as(what).isEqualTo(Role.PAVING);
        assertThat(Houses.cells(grid, Role.RAIL)).as(what).isNotEmpty();
    }

    @Test
    void each_family_s_yard_has_what_its_trade_is_known_by() {
        var known = java.util.Map.of(Workshop.FORGE, List.of(Role.CHIMNEY, Role.SMITHS_ANVIL, Role.SMITHS_FORGE, Role.QUENCH_TUB, Role.AWNING),
                Workshop.FLETCHER, List.of(Role.TARGET, Role.HAY), Workshop.MASON, List.of(Role.MASONRY, Role.DRESSED),
                Workshop.BUILDERS, List.of(Role.LUMBER, Role.MASONRY), Workshop.FARMSTEAD, List.of(Role.GATE, Role.HAY),
                Workshop.FISHER, List.of(Role.CHAIN, Role.BEAM), Workshop.INN, List.of(Role.LUMBER, Role.CANOPY),
                Workshop.LODGE, List.of(Role.CHAIN, Role.BEAM), Workshop.STABLES, List.of(Role.GATE, Role.HAY, Role.CAULDRON));
        for (var kind : Workshop.values()) {
            var plan = ((Outcome.Built) generate(kind, 1, 10, 8 + yard(kind), "oak", 1)).plan();
            for (var role : known.get(kind)) {
                assertThat(Houses.cells(plan.grid(), role)).as(kind + " " + role).isNotEmpty();
            }
            assertThat(plan.anchors(Anchor.Kind.WORK_SPOT)).as(kind + ": where its craftsman works").isNotEmpty();
        }
    }

    @Test
    void a_workshop_grows_on_its_lot_the_same_house_with_more_in_its_yard() {
        for (var kind : Workshop.values()) {
            for (var palette : PALETTES) {
                for (long seed = 0; seed < SEEDS; seed++) {
                    int depth = 8 + yard(kind);
                    if (!(generate(kind, 1, 10, depth, palette, seed) instanceof Outcome.Built first)) {
                        continue;
                    }
                    for (int grade = 2; grade <= kind.grades(); grade++) {
                        var what = kind + " grade " + grade + " " + palette + " seed " + seed;
                        var grown = generate(kind, grade, 10, depth, palette, seed);
                        assertThat(grown).as(what).isInstanceOf(Outcome.Built.class);
                        var plan = ((Outcome.Built) grown).plan();
                        assertThat(plan.front()).as(what).isEqualTo(first.plan().front());
                        assertThat(plan.anchors(Anchor.Kind.ENTRANCE)).as(what).isEqualTo(first.plan().anchors(Anchor.Kind.ENTRANCE));
                    }
                }
            }
        }
    }

    @Test
    void a_workshop_is_the_same_every_time_it_is_asked_for() {
        var once = generate(Workshop.FORGE, 3, 10, 13, "spruce_stone", 7);
        var again = generate(Workshop.FORGE, 3, 10, 13, "spruce_stone", 7);
        assertThat(once).isInstanceOf(Outcome.Built.class);
        assertThat(((Outcome.Built) again).plan().grid()).isEqualTo(((Outcome.Built) once).plan().grid());
    }

    @Test
    void a_grade_past_the_family_s_last_or_too_small_a_lot_is_no_workshop() {
        assertThat(generate(Workshop.MASON, Workshop.MASON.grades() + 1, 10, 13, "oak", 1)).isInstanceOf(Outcome.Inviable.class);
        assertThat(generate(Workshop.MASON, 1, 9, 9, "oak", 1)).isInstanceOf(Outcome.Inviable.class);
    }

    /** Decision forja-e-armas §5: the weaponsmith's grade holds every station a weapon is made at, and no job site more. */
    @Test
    void the_forge_from_its_second_grade_holds_every_station_a_weapon_is_made_at() {
        var all = List.of(Role.SMITHS_FORGE, Role.SMITHS_ANVIL, Role.QUENCH_TUB, Role.GRINDING_WHEEL, Role.ARMOURERS_BENCH);
        int seen = 0;
        for (var palette : PALETTES) {
            for (long seed = 0; seed < SEEDS; seed++) {
                for (int grade = 1; grade <= Workshop.FORGE.grades(); grade++) {
                    if (!(generate(Workshop.FORGE, grade, 10, 8 + yard(Workshop.FORGE), palette, seed) instanceof Outcome.Built built)) {
                        continue;
                    }
                    seen++;
                    var what = "forge grade " + grade + " " + palette + " seed " + seed;
                    var grid = built.plan().grid();
                    for (var role : all) {
                        boolean later = role == Role.GRINDING_WHEEL || role == Role.ARMOURERS_BENCH;
                        assertThat(Houses.cells(grid, role)).as(what + " " + role).hasSize(grade == 1 && later ? 0 : 1);
                    }
                    // The stations are no job sites: the workstations are still one for each grade.
                    assertThat(built.plan().anchors(Anchor.Kind.WORKSTATION)).as(what).hasSize(grade);
                    assertThat(Houses.cells(grid, Role.CAULDRON)).as(what + ": no job site of another trade").isEmpty();
                }
            }
        }
        assertThat(seen).isGreaterThan(0);
    }
}
