package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.structure.HallGenerator;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Grounds;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The town hall grows a grade where it stands (docs/decisions/integracao-dos-geradores.md, step 2b):
 * raised in the middle of a plot as large as its last grade, it keeps the rest as its grounds and
 * grows over them, facing as it faced, its door on the old door's line.
 */
class SeatGrowthTest {

    private static final Terrain FLAT = (x, z) -> new Terrain.Column(63, Terrain.Surface.BUILDABLE);
    private static final ResourceId HALL = VillageLevel.TOWN_HALL;
    private static final ResourceId MANOR = VillageLevel.MANOR;

    private final ConstructionService service = new ConstructionService(new InMemoryVillageRepository(),
            new LotPlanner(LotPlanner.Settings.defaults()), new MaterialCosts(Map.of()), (group, item) -> false);
    private final Village village = Village.found(new VillageId(new UUID(0, 21)),
            VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Paço", 1L, 0L);

    private static Blueprint seat(int grade, int width, int depth, long seed) {
        return Structures.emit(new StructureRecipe(HallGenerator.TYPE, HallGenerator.VERSION, width, depth, grade, 0,
                Palettes.DEFAULT, seed)).orElseThrow().blueprint();
    }

    /** A hall standing on its lot, turned as its builders turned it. */
    private record Built(Lot lot, int rotation) {
    }

    /** A hall raised on a plot of 27 by 27 set aside by the bell, its builders done and the bell moved in. */
    private Built builtHall(Blueprint hall) {
        village.plan().add(new Lot(Plots.of(HALL), new Position(10, 63, 10), 27, 27));
        assertThat(service.start(village, HALL, hall, FLAT, com.devscafe.citymustgrow.core.village.Placement.CENTER, true))
                .isEqualTo(Outcome.STARTED);
        var work = village.construction().orElseThrow();
        service.finish(village);
        var lot = work.lot();
        village.relocate(new Position(lot.origin().x() + lot.width() / 2, 64, lot.origin().z() + lot.depth() / 2));
        return new Built(lot, work.rotation());
    }

    @Test
    void a_hall_raised_on_its_plot_keeps_the_rest_as_its_grounds() {
        var hall = seat(1, 15, 13, 5L);
        village.plan().add(new Lot(Plots.of(HALL), new Position(10, 63, 10), 27, 27));

        assertThat(service.start(village, HALL, hall, FLAT, com.devscafe.citymustgrow.core.village.Placement.CENTER, true))
                .isEqualTo(Outcome.STARTED);

        var lot = village.construction().orElseThrow().lot();
        assertThat(lot.origin()).isEqualTo(new Position(16, 63, 17));
        assertThat(Plots.plotFor(village.plan(), HALL)).isEmpty();
        assertThat(Grounds.area(village.plan(), lot)).contains(new Lot(HALL, new Position(10, 63, 10), 27, 27));
    }

    @Test
    void without_grounds_the_plot_is_taken_as_before() {
        village.plan().add(new Lot(Plots.of(HALL), new Position(10, 63, 10), 27, 27));

        service.start(village, HALL, seat(1, 15, 13, 5L), FLAT);

        assertThat(village.plan().lots()).singleElement().satisfies(lot -> assertThat(lot.building()).isEqualTo(HALL));
    }

    @Test
    void a_hall_given_up_before_it_stands_gives_its_plot_back_whole() {
        var hall = seat(1, 15, 13, 5L);
        village.plan().add(new Lot(Plots.of(HALL), new Position(10, 63, 10), 27, 27));
        service.start(village, HALL, hall, FLAT, com.devscafe.citymustgrow.core.village.Placement.CENTER, true);

        service.abandon(village, hall);

        assertThat(village.plan().lots()).containsExactly(new Lot(Plots.of(HALL), new Position(10, 63, 10), 27, 27));
    }

    @Test
    void the_hall_grows_into_a_manor_over_its_grounds_facing_as_it_faced_its_door_on_the_same_line() {
        for (long seed = 1; seed <= 12; seed++) {
            var village = Village.found(new VillageId(new UUID(1, seed)), VillageSite.at(new Position(0, 64, 0),
                    Landscape.PLAINS), "Paço", 1L, 0L);
            var hall = seat(1, 15, 13, seed);
            var manor = seat(2, 19, 15, seed);
            village.plan().add(new Lot(Plots.of(HALL), new Position(10, 63, 10), 27, 27));
            service.start(village, HALL, hall, FLAT, com.devscafe.citymustgrow.core.village.Placement.CENTER, true);
            var old = village.construction().orElseThrow().lot();
            int turned = village.construction().orElseThrow().rotation();
            service.finish(village);
            // The bell moves into the hall: the plaza is inside it, and the hall still grows.
            village.relocate(new Position(old.origin().x() + 7, 64, old.origin().z() + 6));

            assertThat(service.upgrade(village, old, hall, turned, MANOR, manor, FLAT)).as("seed " + seed)
                    .isEqualTo(Outcome.STARTED);

            var work = village.construction().orElseThrow();
            var lot = work.lot();
            assertThat(lot.building()).isEqualTo(MANOR);
            assertThat(Grounds.holds(lot, old)).as("seed " + seed).isTrue();
            assertThat(Grounds.holds(new Lot(MANOR, new Position(10, 63, 10), 27, 27), lot)).isTrue();
            assertThat(manor.front().rotated(work.rotation())).as("seed " + seed).isEqualTo(hall.front().rotated(turned));
            var oldDoor = GeneratedPlaces.of(old, hall.id(), turned, Anchor.Kind.ENTRANCE).getFirst().at();
            var newDoor = GeneratedPlaces.of(lot, manor.id(), work.rotation(), Anchor.Kind.ENTRANCE).getFirst().at();
            var front = hall.front().rotated(turned);
            if (front.dx() == 0) {
                assertThat(newDoor.x()).as("seed " + seed).isEqualTo(oldDoor.x());
            } else {
                assertThat(newDoor.z()).as("seed " + seed).isEqualTo(oldDoor.z());
            }
            assertThat(Grounds.area(village.plan(), lot)).as("seed " + seed)
                    .contains(new Lot(MANOR, new Position(10, 63, 10), 27, 27));
            assertThat(VillageLevel.hasTownHall(village)).isTrue();
        }
    }

    @Test
    void the_manor_grows_into_a_castle_on_what_is_left_of_its_grounds() {
        for (long seed = 1; seed <= 8; seed++) {
            var village = Village.found(new VillageId(new UUID(2, seed)), VillageSite.at(new Position(0, 64, 0),
                    Landscape.PLAINS), "Castelo", 1L, 0L);
            var hall = seat(1, 15, 13, seed);
            var manor = seat(2, 19, 15, seed);
            var castle = seat(3, 25, 23, seed);
            var plot = new Lot(Plots.of(HALL), new Position(10, 63, 10), 27, 27);
            village.plan().add(plot);
            service.start(village, HALL, hall, FLAT, com.devscafe.citymustgrow.core.village.Placement.CENTER, true);
            var first = village.construction().orElseThrow();
            service.finish(village);
            village.relocate(new Position(first.lot().origin().x() + 7, 64, first.lot().origin().z() + 6));
            service.upgrade(village, first.lot(), hall, first.rotation(), MANOR, manor, FLAT);
            var second = village.construction().orElseThrow();
            service.finish(village);

            assertThat(service.upgrade(village, second.lot(), manor, second.rotation(), VillageLevel.CASTLE, castle, FLAT))
                    .as("seed " + seed).isEqualTo(Outcome.STARTED);

            var third = village.construction().orElseThrow();
            assertThat(third.lot().building()).isEqualTo(VillageLevel.CASTLE);
            assertThat(Grounds.holds(third.lot(), second.lot())).isTrue();
            assertThat(Grounds.holds(plot, third.lot())).as("seed " + seed).isTrue();
            var front = hall.front().rotated(first.rotation());
            assertThat(castle.front().rotated(third.rotation())).as("seed " + seed).isEqualTo(front);
            var hallDoor = GeneratedPlaces.of(first.lot(), hall.id(), first.rotation(), Anchor.Kind.ENTRANCE).getFirst().at();
            var keepDoor = GeneratedPlaces.of(third.lot(), castle.id(), third.rotation(), Anchor.Kind.ENTRANCE).getFirst().at();
            assertThat(front.dx() == 0 ? keepDoor.x() : keepDoor.z()).as("seed " + seed)
                    .isEqualTo(front.dx() == 0 ? hallDoor.x() : hallDoor.z());
            assertThat(VillageLevel.hasTownHall(village)).isTrue();
        }
    }

    @Test
    void a_way_laid_across_its_grounds_is_built_over() {
        var hall = seat(1, 15, 13, 5L);
        var old = builtHall(hall);
        // A footpath along the hall's side, on its grounds, where the manor will stand.
        int path = old.lot().origin().x() - 1;
        Terrain pathed = (x, z) -> new Terrain.Column(63, x == path ? Terrain.Surface.WAY : Terrain.Surface.BUILDABLE);

        assertThat(service.upgrade(village, old.lot(), hall, old.rotation(), MANOR, seat(2, 19, 15, 5L), pathed))
                .isEqualTo(Outcome.STARTED);
        assertThat(village.construction().orElseThrow().lot().origin().x()).isLessThanOrEqualTo(path);
    }

    @Test
    void the_hall_grows_over_the_ways_round_it_but_no_other_building_does() {
        // Fourth playtest: a vanilla village's paths ran round the hall on three sides, off its grounds.
        var hall = seat(1, 15, 13, 5L);
        var old = new Lot(HALL, new Position(0, 63, 0), hall.width(), hall.depth());
        village.plan().add(old);
        village.relocate(new Position(7, 64, 6));
        Terrain pathed = (x, z) -> new Terrain.Column(63, x == -1 || x == 15 || z == -1 || z == 13
                ? Terrain.Surface.WAY : Terrain.Surface.BUILDABLE);

        assertThat(service.upgrade(village, old, hall, 0, MANOR, seat(2, 19, 15, 5L), pathed)).isEqualTo(Outcome.STARTED);

        // A house boxed in the same way stays as it is.
        var planner = new LotPlanner(LotPlanner.Settings.defaults());
        var house = new Lot(ResourceId.parse("citymustgrow:house"), new Position(40, 63, 40), 5, 5);
        Terrain boxed = (x, z) -> new Terrain.Column(63, x == 39 || x == 45 || z == 39 || z == 45
                ? Terrain.Surface.WAY : Terrain.Surface.BUILDABLE);
        assertThat(planner.enlarge(house, ResourceId.parse("citymustgrow:improved_house"), 7, 7, new Position(0, 64, 0),
                new com.devscafe.citymustgrow.core.village.VillagePlan(), boxed)).isEmpty();
    }

    @Test
    void a_hall_with_no_room_to_grow_as_it_faces_grows_turned_over_its_grounds() {
        // Fourth playtest: a hall with its grounds, a farm and a house close either side of it, east
        // and west: the manor is too wide to grow as the hall faced, but fits turned a quarter.
        var hall = seat(1, 15, 13, 5L);
        var lot = new Lot(HALL, new Position(0, 63, 0), hall.width(), hall.depth());
        village.plan().add(lot);
        Grounds.setAside(village.plan(), lot, new Lot(HALL, new Position(-1, 63, -1), hall.width() + 2, hall.depth() + 2));
        village.relocate(new Position(7, 64, 6));
        var old = new Built(lot, 0);
        village.plan().add(new Lot(ResourceId.parse("citymustgrow:farm"), new Position(-6, 63, 0), 3, 3));
        village.plan().add(new Lot(ResourceId.parse("citymustgrow:house"), new Position(17, 63, 0), 3, 3));
        int before = village.plan().lots().size();

        assertThat(service.upgrade(village, old.lot(), hall, old.rotation(), MANOR, seat(2, 19, 15, 5L), FLAT))
                .isEqualTo(Outcome.STARTED);
        var manor = village.construction().orElseThrow().lot();
        assertThat(manor.width()).as("turned: its long side along z").isEqualTo(15);
        assertThat(village.plan().lots()).noneMatch(other -> Grounds.isGrounds(other) && other.overlaps(manor, 0));
        assertThat(village.plan().lots().size()).isLessThanOrEqualTo(before);
    }

    @Test
    void a_hall_standing_on_the_plaza_grows_where_it_stands() {
        // Fourth playtest: the hall stood over the village's center, so every lot it could grow into
        // reached into the plaza and was refused; the castle never came.
        var hall = seat(1, 15, 13, 5L);
        var old = new Lot(HALL, new Position(0, 63, 0), hall.width(), hall.depth());
        village.plan().add(old);
        village.relocate(new Position(7, 64, 6));

        assertThat(service.upgrade(village, old, hall, 0, MANOR, seat(2, 19, 15, 5L), FLAT)).isEqualTo(Outcome.STARTED);
        var manor = village.construction().orElseThrow().lot();
        assertThat(manor.origin().x()).isLessThanOrEqualTo(0);
        assertThat(manor.maxX()).isGreaterThanOrEqualTo(old.maxX());
    }

    @Test
    void a_seat_with_no_room_round_it_does_not_grow() {
        var hall = seat(1, 15, 13, 5L);
        // A hall raised where it stands, no grounds kept: a house right beside it.
        var old = new Lot(HALL, new Position(0, 63, 0), hall.width(), hall.depth());
        village.plan().add(old);
        village.plan().add(new Lot(ResourceId.parse("citymustgrow:house"), new Position(old.maxX() + 2, 63, 0), 5, 5));
        village.relocate(new Position(7, 64, 6));

        assertThat(service.upgrade(village, old, hall, 0, MANOR, seat(2, 19, 15, 5L), FLAT)).isEqualTo(Outcome.NO_ROOM);
        assertThat(village.plan().lots()).contains(old);
    }

    @Test
    void a_seat_with_no_grounds_grows_where_the_ground_round_it_is_free() {
        var hall = seat(1, 15, 13, 5L);
        var old = new Lot(HALL, new Position(0, 63, 0), hall.width(), hall.depth());
        village.plan().add(old);
        village.relocate(new Position(7, 64, 6));

        assertThat(service.upgrade(village, old, hall, 0, MANOR, seat(2, 19, 15, 5L), FLAT)).isEqualTo(Outcome.STARTED);

        assertThat(Grounds.holds(village.construction().orElseThrow().lot(), old)).isTrue();
        assertThat(village.plan().lots()).noneMatch(Grounds::isGrounds);
    }

    @Test
    void a_building_from_a_template_grows_round_its_middle() {
        var shed = new Blueprint(ResourceId.parse("citymustgrow:shed"), 3, 1, 3,
                List.of(new Placement(0, 0, 0, 0, Placement.Kind.SOLID)), Map.of(0, ResourceId.parse("oak_planks")),
                Facing.SOUTH);
        var barn = new Blueprint(ResourceId.parse("citymustgrow:barn"), 7, 1, 5,
                List.of(new Placement(0, 0, 0, 0, Placement.Kind.SOLID)), Map.of(0, ResourceId.parse("oak_planks")),
                Facing.EAST);
        var old = new Lot(HALL, new Position(10, 63, 20), 3, 3);

        var grown = ConstructionService.inPlace(old, shed, 0, MANOR, barn);

        // The barn's front (east) turned to face south, as the shed did: a quarter turn, five wide and seven deep.
        assertThat(barn.front().rotated(grown.rotation())).isEqualTo(Facing.SOUTH);
        assertThat(grown.lot()).isEqualTo(new Lot(MANOR, new Position(9, 63, 18), 5, 7));
    }
}
