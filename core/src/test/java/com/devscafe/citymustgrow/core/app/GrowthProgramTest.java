package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.structure.HallGenerator;
import com.devscafe.citymustgrow.core.structure.HouseGenerator;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The growth program (docs/decisions/formula-das-vilas.md, step 1): what holds a building back,
 * and how one is raised (on new land, by improving one that stands) or an old seat retired, with
 * the world behind ports.
 */
class GrowthProgramTest {

    private static final Terrain FLAT = (x, z) -> new Terrain.Column(63, Terrain.Surface.BUILDABLE);
    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final ResourceId IMPROVED = ResourceId.parse("citymustgrow:improved_house");
    private static final Blueprint SMALL = house(7, 7, 1, 1, 3L);
    private static final Blueprint LARGE = house(9, 9, 2, 2, 4L);
    private static final BuildingType HOUSE_TYPE = new BuildingType(HOUSE, Map.of(), List.of(SMALL.id())).upgradingTo(IMPROVED);
    private static final BuildingType IMPROVED_TYPE = new BuildingType(IMPROVED, Map.of(), List.of(LARGE.id()));
    private static final BuildingType HALL_TYPE = new BuildingType(VillageLevel.TOWN_HALL, Map.of(), List.of());

    private final ConstructionService service = new ConstructionService(new InMemoryVillageRepository(),
            new LotPlanner(LotPlanner.Settings.defaults()), new MaterialCosts(Map.of()), (group, item) -> false);
    private final Village village = Village.found(new VillageId(new UUID(0, 31)),
            VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Programa", 1L, 0L);
    private final Map<ResourceId, Blueprint> blueprints = new LinkedHashMap<>(Map.of(SMALL.id(), SMALL, LARGE.id(), LARGE));
    private final List<GrowthProgram.Built> built = new ArrayList<>();
    private final List<Lot> forgotten = new ArrayList<>();

    private static Blueprint house(int width, int depth, int floors, int beds, long seed) {
        return Structures.emit(new StructureRecipe(HouseGenerator.TYPE, HouseGenerator.VERSION, width, depth, floors, beds,
                Palettes.DEFAULT, seed)).orElseThrow().blueprint();
    }

    private static Blueprint hall(int grade, long seed) {
        return Structures.emit(new StructureRecipe(HallGenerator.TYPE, HallGenerator.VERSION, 15, 13, grade, 0, Palettes.DEFAULT,
                seed)).orElseThrow().blueprint();
    }

    private record Hands(boolean start, int librarian, int cartographer, boolean takeDown) implements GrowthProgram.Hands {
        @Override
        public boolean mayStart(Village village) {
            return start;
        }

        @Override
        public int librarian(Village village) {
            return librarian;
        }

        @Override
        public int cartographer(Village village) {
            return cartographer;
        }

        @Override
        public boolean mayTakeDown() {
            return takeDown;
        }
    }

    private GrowthProgram program(GrowthProgram.Hands hands) {
        var progression = new Progression(List.of(), List.of(HOUSE_TYPE, IMPROVED_TYPE, HALL_TYPE));
        GrowthProgram.Designs designs = new GrowthProgram.Designs() {
            @Override
            public Optional<Blueprint> find(ResourceId blueprint) {
                return Optional.ofNullable(blueprints.get(blueprint));
            }

            @Override
            public Optional<Blueprint> dressed(ResourceId template, Village village) {
                return Optional.ofNullable(blueprints.get(template));
            }
        };
        GrowthProgram.Works works = new GrowthProgram.Works() {
            @Override
            public List<GrowthProgram.Built> of(VillageId village) {
                return List.copyOf(built);
            }

            @Override
            public void forget(VillageId village, Lot lot) {
                forgotten.add(lot);
                built.removeIf(known -> known.lot().equals(lot));
            }
        };
        return new GrowthProgram(progression, service, designs, works, hands);
    }

    /** Raises {@code type} and finishes it at once, remembered as the world would. */
    private Lot raised(GrowthProgram program, BuildingType type, ResourceId template) {
        assertThat(program.raise(village, type, template, FLAT)).isEqualTo(Outcome.STARTED);
        var work = village.construction().orElseThrow();
        service.finish(village);
        built.add(new GrowthProgram.Built(work.lot(), work.blueprint(), work.rotation()));
        return work.lot();
    }

    @Test
    void nothing_starts_unless_the_village_may_work_and_has_whom_to_decide_and_site_it() {
        assertThat(program(new Hands(false, 1, 1, true)).held(village, HOUSE_TYPE)).contains(Outcome.NOT_NOW);
        assertThat(program(new Hands(true, 0, 1, true)).held(village, HOUSE_TYPE)).contains(Outcome.NO_LIBRARIAN);
        assertThat(program(new Hands(true, 1, 0, true)).held(village, HOUSE_TYPE)).contains(Outcome.NO_CARTOGRAPHER);
        assertThat(program(new Hands(true, 1, 1, true)).held(village, HOUSE_TYPE)).isEmpty();
        // The town hall brings the librarian's and the cartographer's workstations: it waits for neither.
        assertThat(program(new Hands(true, 0, 0, true)).held(village, HALL_TYPE)).isEmpty();
        assertThat(program(new Hands(false, 0, 0, true)).held(village, HALL_TYPE)).contains(Outcome.NOT_NOW);
        assertThat(program(GrowthProgram.Hands.ALWAYS).held(village, HOUSE_TYPE)).isEmpty();
    }

    @Test
    void a_building_goes_up_on_a_lot_of_its_own_from_its_dressed_design() {
        var program = program(GrowthProgram.Hands.ALWAYS);

        var lot = raised(program, HOUSE_TYPE, SMALL.id());

        assertThat(lot.building()).isEqualTo(HOUSE);
        assertThat(GrowthProgram.standing(village)).containsExactly(lot);
        assertThat(program.raise(village, HOUSE_TYPE, ResourceId.parse("citymustgrow:nowhere"), FLAT)).isEqualTo(Outcome.NO_TEMPLATE);
    }

    @Test
    void a_better_building_improves_one_that_stands_and_the_old_one_is_forgotten() {
        var program = program(GrowthProgram.Hands.ALWAYS);
        var house = raised(program, HOUSE_TYPE, SMALL.id());

        assertThat(program.raise(village, IMPROVED_TYPE, LARGE.id(), FLAT)).isEqualTo(Outcome.STARTED);

        var work = village.construction().orElseThrow();
        assertThat(work.lot().building()).isEqualTo(IMPROVED);
        assertThat(work.replaces()).hasValueSatisfying(old -> assertThat(old.lot()).isEqualTo(house));
        assertThat(forgotten).containsExactly(house);
    }

    @Test
    void a_building_the_village_does_not_know_is_not_improved_but_one_is_raised_beside_it() {
        var program = program(GrowthProgram.Hands.ALWAYS);
        var house = raised(program, HOUSE_TYPE, SMALL.id());
        built.clear();

        assertThat(program.raise(village, IMPROVED_TYPE, LARGE.id(), FLAT)).isEqualTo(Outcome.STARTED);

        var work = village.construction().orElseThrow();
        assertThat(work.replaces()).isEmpty();
        assertThat(work.lot()).isNotEqualTo(house);
        assertThat(forgotten).isEmpty();
    }

    @Test
    void of_two_town_halls_the_older_comes_down() {
        var program = program(GrowthProgram.Hands.ALWAYS);
        var first = hall(1, 5L);
        var second = hall(1, 6L);
        blueprints.put(first.id(), first);
        blueprints.put(second.id(), second);
        var manor = new BuildingType(VillageLevel.MANOR, Map.of(), List.of(second.id()));
        var old = raised(program, HALL_TYPE, first.id());
        assertThat(program.retireOldSeat(village)).as("one hall alone stays").isEmpty();
        var seat = raised(program, manor, second.id());

        assertThat(program.retireOldSeat(village)).contains(old);

        assertThat(village.construction()).hasValueSatisfying(work -> assertThat(work.demolition()).isTrue());
        assertThat(forgotten).containsExactly(old);
        assertThat(seat).isNotEqualTo(old);
    }
}
