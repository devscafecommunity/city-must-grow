package com.devscafe.citymustgrow.core.cartography;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.cartography.OrderDesk.Verdict;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class OrderDeskTest {

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final ResourceId BETTER_HOUSE = ResourceId.parse("citymustgrow:improved_house");
    private static final ResourceId HALL = ResourceId.parse("citymustgrow:town_hall");
    private static final ResourceId FOOD = ResourceId.parse("citymustgrow:food");
    private static final ResourceId SHELTER = ResourceId.parse("citymustgrow:shelter");
    private static final ResourceId TRADES = ResourceId.parse("citymustgrow:trades");
    private static final Lot A_HOUSE = new Lot(HOUSE, new Position(10, 64, 10), 7, 7);
    private static final Lot THE_HALL = new Lot(HALL, new Position(-5, 64, -5), 11, 11);

    /** A village whose land is the square of side 100 round the origin. */
    private static final OrderDesk.Plan PLAN = new OrderDesk.Plan() {
        @Override
        public boolean onLand(int x, int z) {
            return Math.abs(x) <= 50 && Math.abs(z) <= 50;
        }

        @Override
        public List<ResourceId> pinnable() {
            return List.of(HOUSE, BETTER_HOUSE);
        }

        @Override
        public List<ResourceId> needs() {
            return List.of(SHELTER, FOOD, TRADES);
        }

        @Override
        public Optional<Lot> standing(Position origin) {
            return List.of(A_HOUSE, THE_HALL).stream().filter(lot -> lot.origin().equals(origin)).findFirst();
        }

        @Override
        public Optional<ResourceId> improvesInto(Lot lot) {
            return lot.building().equals(HOUSE) ? Optional.of(BETTER_HOUSE) : Optional.empty();
        }

        @Override
        public boolean demolishable(Lot lot) {
            return !lot.building().equals(HALL);
        }
    };

    private static OrderDesk.Ruling rule(Orders orders, Command command) {
        return OrderDesk.rule(orders, command, PLAN);
    }

    @Test
    void a_zone_on_the_land_is_kept_and_its_corners_may_come_in_any_order() {
        var ruling = rule(Orders.NONE, new Command.MarkZone(Zone.between(ZoneKind.FARMLAND, 20, 30, 5, 10)));

        assertThat(ruling.verdict()).isEqualTo(Verdict.DONE);
        assertThat(ruling.orders().zones()).containsExactly(new Zone(ZoneKind.FARMLAND, 5, 10, 20, 30));
        assertThat(ruling.orders().zoneAt(12, 20)).isPresent();
        assertThat(ruling.orders().zoneAt(21, 20)).isEmpty();
    }

    @Test
    void a_zone_too_thin_too_big_off_the_land_or_over_another_is_refused_and_changes_nothing() {
        var one = rule(Orders.NONE, new Command.MarkZone(Zone.between(ZoneKind.RESIDENTIAL, 0, 0, 9, 9))).orders();

        assertThat(rule(one, new Command.MarkZone(Zone.between(ZoneKind.FARMLAND, 20, 20, 21, 30))).verdict())
                .isEqualTo(Verdict.BAD_SIZE);
        assertThat(rule(one, new Command.MarkZone(Zone.between(ZoneKind.FARMLAND, 20, 20, 22, 22))).verdict())
                .isEqualTo(Verdict.DONE); // three columns is the least
        assertThat(rule(one, new Command.MarkZone(Zone.between(ZoneKind.FARMLAND, -48, -48, 48, 48))).verdict())
                .isEqualTo(Verdict.BAD_SIZE);
        assertThat(rule(one, new Command.MarkZone(Zone.between(ZoneKind.FARMLAND, 60, 60, 70, 70))).verdict())
                .isEqualTo(Verdict.OFF_LAND);
        var over = rule(one, new Command.MarkZone(Zone.between(ZoneKind.KEEP_CLEAR, 9, 9, 15, 15)));
        assertThat(over.verdict()).isEqualTo(Verdict.OVERLAPS);
        assertThat(over.orders()).isEqualTo(one);
    }

    @Test
    void a_land_holds_at_most_so_many_zones() {
        var orders = Orders.NONE;
        for (int i = 0; i < Orders.MOST_ZONES; i++) {
            int x = -48 + (i % 6) * 16;
            int z = -48 + (i / 6) * 16;
            orders = rule(orders, new Command.MarkZone(Zone.between(ZoneKind.WORKSHOP, x, z, x + 4, z + 4))).orders();
        }
        assertThat(orders.zones()).hasSize(Orders.MOST_ZONES);

        assertThat(rule(orders, new Command.MarkZone(Zone.between(ZoneKind.WORKSHOP, 45, 45, 48, 48))).verdict())
                .isEqualTo(Verdict.TOO_MANY);
    }

    @Test
    void a_zone_is_given_back_by_a_column_of_it() {
        var one = rule(Orders.NONE, new Command.MarkZone(Zone.between(ZoneKind.KEEP_CLEAR, 0, 0, 9, 9))).orders();

        assertThat(rule(one, new Command.ClearZone(30, 30)).verdict()).isEqualTo(Verdict.NO_SUCH_ZONE);
        assertThat(rule(one, new Command.ClearZone(4, 4)).orders().zones()).isEmpty();
    }

    @Test
    void only_what_the_growth_allows_is_pinned_and_its_spot_must_be_on_the_land() {
        assertThat(rule(Orders.NONE, new Command.PinBuilding(HALL, Optional.empty())).verdict()).isEqualTo(Verdict.NOT_ALLOWED);
        assertThat(rule(Orders.NONE, new Command.PinBuilding(HOUSE, Optional.of(new Position(80, 64, 0)))).verdict())
                .isEqualTo(Verdict.OFF_LAND);

        var pinned = rule(Orders.NONE, new Command.PinBuilding(HOUSE, Optional.of(new Position(20, 64, 0))));

        assertThat(pinned.done()).isTrue();
        assertThat(pinned.orders().pin()).contains(new Pin(HOUSE, Optional.of(new Position(20, 64, 0)), Optional.empty()));
        assertThat(rule(pinned.orders(), new Command.Unpin()).orders().pin()).isEmpty();
        assertThat(pinned.orders().fulfilled(BETTER_HOUSE)).isEqualTo(pinned.orders());
        assertThat(pinned.orders().fulfilled(HOUSE).pin()).isEmpty();
    }

    @Test
    void a_need_moves_in_the_order_and_the_village_takes_its_own_back_on_reset() {
        var up = rule(Orders.NONE, new Command.Prioritise(TRADES, -1));
        assertThat(up.orders().first()).containsExactly(SHELTER, TRADES, FOOD);

        var top = rule(Orders.NONE, new Command.Prioritise(TRADES, -10));
        assertThat(top.orders().first()).containsExactly(TRADES, SHELTER, FOOD);

        var down = rule(Orders.NONE, new Command.Prioritise(SHELTER, 1));
        assertThat(down.orders().first()).containsExactly(FOOD, SHELTER, TRADES);

        assertThat(rule(Orders.NONE, new Command.Prioritise(ResourceId.parse("citymustgrow:faith"), -1)).verdict())
                .isEqualTo(Verdict.NO_SUCH_NEED);
        assertThat(rule(top.orders(), new Command.ResetPriorities()).orders().first()).isEmpty();
    }

    @Test
    void a_building_standing_is_ordered_down_once_the_order_taken_back_and_never_the_hall() {
        var down = rule(Orders.NONE, new Command.Demolish(A_HOUSE.origin()));
        assertThat(down.orders().demolitions()).containsExactly(A_HOUSE.origin());

        assertThat(rule(down.orders(), new Command.Demolish(A_HOUSE.origin())).orders().demolitions()).isEmpty();
        assertThat(rule(Orders.NONE, new Command.Demolish(THE_HALL.origin())).verdict()).isEqualTo(Verdict.NOT_ALLOWED);
        assertThat(rule(Orders.NONE, new Command.Demolish(new Position(1, 2, 3))).verdict()).isEqualTo(Verdict.NO_SUCH_LOT);
        assertThat(down.orders().demolished(A_HOUSE.origin()).demolitions()).isEmpty();
    }

    @Test
    void at_most_so_many_buildings_wait_to_come_down() {
        var full = Orders.NONE.withDemolitions(list -> {
            for (int i = 0; i < Orders.MOST_DEMOLITIONS; i++) {
                list.add(new Position(100 + i, 64, 0));
            }
            return list;
        });

        assertThat(rule(full, new Command.Demolish(A_HOUSE.origin())).verdict()).isEqualTo(Verdict.TOO_MANY);
    }

    @Test
    void an_improvement_pins_what_the_building_grows_into_on_its_own_lot() {
        var ruling = rule(Orders.NONE, new Command.Upgrade(A_HOUSE.origin()));

        assertThat(ruling.orders().pin()).contains(new Pin(BETTER_HOUSE, Optional.empty(), Optional.of(A_HOUSE.origin())));
        assertThat(rule(Orders.NONE, new Command.Upgrade(THE_HALL.origin())).verdict()).isEqualTo(Verdict.NOT_ALLOWED);
        assertThat(rule(Orders.NONE, new Command.Upgrade(new Position(7, 7, 7))).verdict()).isEqualTo(Verdict.NO_SUCH_LOT);
    }

    @Test
    void a_road_runs_between_two_points_of_the_land_neither_too_short_nor_too_long() {
        var road = rule(Orders.NONE, new Command.DrawRoad(new Position(0, 64, 0), new Position(30, 64, 10)));
        assertThat(road.orders().roads()).containsExactly(Road.between(new Position(0, 64, 0), new Position(30, 64, 10)));

        assertThat(rule(Orders.NONE, new Command.DrawRoad(new Position(0, 64, 0), new Position(1, 64, 0))).verdict())
                .isEqualTo(Verdict.BAD_SIZE);
        assertThat(rule(Orders.NONE, new Command.DrawRoad(new Position(0, 64, 0), new Position(70, 64, 0))).verdict())
                .isEqualTo(Verdict.OFF_LAND);
        assertThat(rule(road.orders(), new Command.CancelRoad(1)).verdict()).isEqualTo(Verdict.NO_SUCH_ROAD);
        assertThat(rule(road.orders(), new Command.CancelRoad(-1)).verdict()).isEqualTo(Verdict.NO_SUCH_ROAD);
        assertThat(rule(road.orders(), new Command.CancelRoad(0)).orders().roads()).isEmpty();

        var full = Orders.NONE.withRoads(list -> {
            for (int i = 0; i < Orders.MOST_ROADS; i++) {
                list.add(Road.between(new Position(0, 64, i), new Position(10, 64, i)));
            }
            return list;
        });
        assertThat(rule(full, new Command.DrawRoad(new Position(0, 64, 0), new Position(30, 64, 10))).verdict())
                .isEqualTo(Verdict.TOO_MANY);
    }
}
