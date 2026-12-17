package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The craftsmen's workshops: a house with the trade's workstation in it and a work yard before its door. */
class WorkshopGeneratorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final List<String> PALETTES = List.of("oak", "spruce_stone", "birch_brick", "acacia", "sandstone",
            "sandstone_stone");
    private static final int SEEDS = 4;
    /** The sizes the shipped workshops are asked for. */
    private static final int SMALLEST = 10;
    private static final int LARGEST = 12;
    private static final List<Role> STATIONS = java.util.Arrays.stream(WorkshopGenerator.Trade.values())
            .map(WorkshopGenerator.Trade::station).toList();

    private static Outcome generate(WorkshopGenerator.Trade trade, int width, int depth, String palette, long seed) {
        return Structures.generate(new StructureRecipe(trade.type(), WorkshopGenerator.VERSION, width, depth, 1, 1, palette, seed));
    }

    @Test
    void every_trade_has_a_generator_of_its_own() {
        for (var trade : WorkshopGenerator.Trade.values()) {
            assertThat(Structures.generator(trade.type())).as(trade.type()).isPresent();
        }
        assertThat(STATIONS).doesNotHaveDuplicates();
    }

    @Test
    void a_workshop_is_a_sound_house_with_its_trade_s_one_workstation_and_a_fenced_yard_before_its_door() {
        for (var trade : WorkshopGenerator.Trade.values()) {
            int built = 0;
            int asked = 0;
            for (int width = SMALLEST; width <= LARGEST; width++) {
                for (int depth = SMALLEST; depth <= LARGEST; depth++) {
                    for (var palette : PALETTES) {
                        for (long seed = 0; seed < SEEDS; seed++) {
                            asked++;
                            var outcome = generate(trade, width, depth, palette, seed);
                            if (!(outcome instanceof Outcome.Built found)) {
                                continue;
                            }
                            built++;
                            var plan = found.plan();
                            var grid = plan.grid();
                            var what = trade + " " + width + "x" + depth + " " + palette + " seed " + seed;
                            assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
                            assertThat(grid.width()).as(what).isEqualTo(width);
                            assertThat(grid.depth()).as(what).isEqualTo(depth);
                            // One workstation, the trade's: a workshop gives one trade.
                            for (var station : STATIONS) {
                                assertThat(Houses.cells(grid, station)).as(what + " " + station)
                                        .hasSize(station == trade.station() ? 1 : 0);
                            }
                            var anchor = plan.anchors(Anchor.Kind.WORKSTATION);
                            assertThat(anchor).as(what).hasSize(1);
                            assertThat(grid.role(anchor.getFirst().x(), anchor.getFirst().y(), anchor.getFirst().z()))
                                    .as(what).isEqualTo(trade.station());
                            assertThat(plan.anchors(Anchor.Kind.BED)).as(what).hasSize(1);
                            // The door looks into the yard, and the yard's fence opens in front of it.
                            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                            assertThat(door.facing()).as(what).isEqualTo(plan.front());
                            int edgeX = plan.front() == Facing.WEST ? 0 : plan.front() == Facing.EAST ? width - 1 : door.x();
                            int edgeZ = plan.front() == Facing.NORTH ? 0 : plan.front() == Facing.SOUTH ? depth - 1 : door.z();
                            assertThat(grid.role(edgeX, 1, edgeZ)).as(what + " the way in").isEqualTo(Role.CLEAR);
                            assertThat(grid.role(edgeX, 0, edgeZ)).as(what).isEqualTo(Role.PAVING);
                            assertThat(Houses.cells(grid, Role.RAIL)).as(what).isNotEmpty();
                        }
                    }
                }
            }
            // Most lots give a workshop: a village asks for one of these sizes and tries three seeds.
            assertThat(built).as(trade + ": " + built + " of " + asked).isGreaterThan(asked * 3 / 4);
        }
    }

    @Test
    void a_workshop_is_the_same_every_time_it_is_asked_for() {
        var once = generate(WorkshopGenerator.Trade.ARMORER, 9, 10, "spruce_stone", 7);
        var again = generate(WorkshopGenerator.Trade.ARMORER, 9, 10, "spruce_stone", 7);
        assertThat(once).isInstanceOf(Outcome.Built.class);
        assertThat(((Outcome.Built) again).plan().grid()).isEqualTo(((Outcome.Built) once).plan().grid());
    }

    @Test
    void too_small_a_lot_has_no_room_for_a_yard() {
        assertThat(generate(WorkshopGenerator.Trade.MASON, 9, 9, "oak", 1)).isInstanceOf(Outcome.Inviable.class);
    }
}
