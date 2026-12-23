package com.devscafe.citymustgrow.common.worldgen;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.core.app.GrowthProgram;
import com.devscafe.citymustgrow.core.app.GrowthReplay;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.structure.Emission;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The dry run of a village's growth with the mod's own content (docs/decisions/formula-das-vilas.md,
 * step 2): what a generated village is made of. Headless: content read from the shipped data pack,
 * buildings drawn by the structure generators, terrain made up.
 */
class GrowthReplayTest {

    static final long SEED = 20261218L;
    static final Position CENTER = new Position(0, 64, 0);
    static final Terrain FLAT = (x, z) -> new Terrain.Column(63, Terrain.Surface.BUILDABLE);
    /** Rolling hills, a pond to the east. */
    static final Terrain HILLS = (x, z) -> {
        if ((x - 40) * (x - 40) + z * z < 64) {
            return new Terrain.Column(61, Terrain.Surface.WATER);
        }
        return new Terrain.Column(63 + (int) Math.round(3 * Math.sin(x / 13.0) + 2 * Math.cos(z / 17.0)),
                Terrain.Surface.BUILDABLE);
    };

    static GrowthReplay.Content content;
    /** The one tag the shipped costs name: the logs, by their names (the tags themselves need the game's registries). */
    static final com.devscafe.citymustgrow.core.economy.ItemGroups LOGS = (group, item) -> group.equals(ResourceId.parse("minecraft:logs"))
            && (item.path().endsWith("_log") || item.path().endsWith("_wood") || item.path().endsWith("_stem")
            || item.path().endsWith("_hyphae"));

    @BeforeAll
    static void load() throws Exception {
        var anyFile = GrowthReplayTest.class.getResource("/data/minecraft/citymustgrow/job/farmer.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        var problems = new ArrayList<String>();
        WorldContent loaded;
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            loaded = ContentLoader.load(resources, 2, problems::add);
        }
        assertThat(problems).isEmpty();
        content = new GrowthReplay.Content(loaded.progression(), loaded.economy(), loaded.rules(), loaded.materials(), LOGS,
                loaded.founding());
    }

    /**
     * The blueprints: what the generators draw; a template (the archer tower is one) stands in as
     * a box of its size, as the dry run needs only its footprint, door and beds.
     */
    static final GrowthProgram.Designs DESIGNS = new GrowthProgram.Designs() {
        @Override
        public Optional<Blueprint> find(ResourceId blueprint) {
            return Structures.emit(blueprint).map(Emission::blueprint).or(() -> template(blueprint));
        }

        @Override
        public Optional<Blueprint> dressed(ResourceId template, Village village) {
            return find(template);
        }
    };

    static final Map<ResourceId, int[]> TEMPLATES = Map.of(ResourceId.parse("citymustgrow:archer_tower"), new int[] {7, 12, 7});

    static Optional<Blueprint> template(ResourceId id) {
        return Optional.ofNullable(TEMPLATES.get(id)).map(size -> {
            var floor = new ArrayList<Placement>();
            for (int x = 0; x < size[0]; x++) {
                for (int z = 0; z < size[2]; z++) {
                    floor.add(new Placement(x, 0, z, 0, Placement.Kind.SOLID));
                }
            }
            return new Blueprint(id, size[0], size[1], size[2], floor, Map.of(0, ResourceId.parse("stone_bricks")), Facing.NORTH);
        });
    }

    static GrowthReplay.Result replay(Terrain terrain, GrowthReplay.Goal goal) {
        return GrowthReplay.replay(content, DESIGNS, VillageSite.at(CENTER, Landscape.PLAINS), SEED, terrain, List.of(), goal);
    }

    /** A capital, grown once for the tests that look at one. */
    static GrowthReplay.Result capital;

    static synchronized GrowthReplay.Result capital() {
        if (capital == null) {
            capital = replay(FLAT, GrowthReplay.Goal.level(6).withAllies(2));
        }
        return capital;
    }

    @Test
    void a_grown_village_keeps_its_avenues_clear_and_lays_them_out_to_its_buildings() {
        var grown = capital();
        var avenues = com.devscafe.citymustgrow.core.planning.Avenues.of(SEED, CENTER);

        assertThat(grown.standing()).filteredOn(lot -> !com.devscafe.citymustgrow.core.village.VillageLevel.isTownHall(lot.building()))
                .hasSizeGreaterThan(50).noneMatch(avenues::crosses);
        // Each avenue is a line of way out of the heart: columns on its line, as far as the village is built along it.
        for (var arm : avenues.arms()) {
            var along = grown.ways().stream()
                    .filter(way -> Math.abs((way.x() - CENTER.x()) * arm.south() - (way.z() - CENTER.z()) * arm.east()) <= 1)
                    .mapToDouble(way -> (way.x() - CENTER.x()) * arm.east() + (way.z() - CENTER.z()) * arm.south())
                    .filter(out -> out >= com.devscafe.citymustgrow.core.planning.Avenues.HEART).sorted().toArray();
            assertThat(along.length).as("columns of way on the line of the avenue at %d", arm.bearing()).isGreaterThan(30);
        }
    }

    @Test
    void a_village_grown_dry_climbs_from_its_town_hall_to_a_capital() {
        capital();
        long began = System.nanoTime();
        var other = GrowthReplay.replay(content, DESIGNS, VillageSite.at(new Position(512, 64, -768), Landscape.PLAINS), SEED, FLAT,
                List.of(), GrowthReplay.Goal.level(6).withAllies(2));
        System.out.printf("another capital, warm: %d steps, %d ms%n", other.steps().size(), (System.nanoTime() - began) / 1_000_000);
        var grown = capital();
        System.out.printf("capital: %d steps, %d days, %d people, %d ms%n", grown.steps().size(), grown.steps().getLast().day(),
                grown.village().population(), (System.nanoTime() - began) / 1_000_000);

        assertThat(grown.stop()).isEqualTo(GrowthReplay.Stop.LEVEL);
        assertThat(grown.village().level()).isEqualTo(6);
        assertThat(grown.steps().getFirst().building()).isEqualTo(ResourceId.parse("citymustgrow:town_hall"));
        assertThat(grown.steps()).extracting(GrowthReplay.Step::level).isSorted();
        assertThat(grown.steps()).extracting(GrowthReplay.Step::index)
                .containsExactlyElementsOf(java.util.stream.IntStream.range(0, grown.steps().size()).boxed().toList());
        // What each level asked was raised on the way.
        var kinds = grown.standing().stream().map(com.devscafe.citymustgrow.core.village.Lot::building).distinct().toList();
        assertThat(kinds).contains(ResourceId.parse("citymustgrow:storehouse"), ResourceId.parse("citymustgrow:builders_workshop"),
                ResourceId.parse("citymustgrow:market"), ResourceId.parse("citymustgrow:well"),
                ResourceId.parse("citymustgrow:archer_tower"), ResourceId.parse("citymustgrow:fletcher"),
                ResourceId.parse("citymustgrow:forge_3"));
        assertThat(grown.steps()).filteredOn(step -> step.kind() == GrowthReplay.Kind.WALL).hasSize(1);
        assertThat(grown.wall()).isNotEmpty();
    }

    @Test
    void a_capital_grown_dry_fits_in_one_structure_its_buildings_apart_and_each_joined_to_the_square() {
        var grown = capital();
        var standing = grown.standing();
        // The formula's spike: a capital within about 85 blocks of its center (docs/decisions/formula-das-vilas.md §4).
        int reach = standing.stream().mapToInt(lot -> Math.max(Math.max(Math.abs(lot.origin().x()), Math.abs(lot.maxX())),
                Math.max(Math.abs(lot.origin().z()), Math.abs(lot.maxZ())))).max().orElseThrow();
        System.out.println("capital reach " + reach + ", " + standing.size() + " buildings, " + grown.ways().size() + " ways");
        assertThat(reach).isLessThanOrEqualTo(85);
        for (int i = 0; i < standing.size(); i++) {
            for (int j = i + 1; j < standing.size(); j++) {
                assertThat(standing.get(i).overlaps(standing.get(j), 0)).as(standing.get(i) + " and " + standing.get(j)).isFalse();
            }
        }
        // No way runs over a building.
        assertThat(grown.ways()).noneMatch(way -> standing.stream().anyMatch(lot -> lot.origin().x() <= way.x()
                && way.x() <= lot.maxX() && lot.origin().z() <= way.z() && way.z() <= lot.maxZ()));
        // Once the village lays paths, its buildings get theirs (one whose door opens onto a way needs none).
        var built = grown.steps().stream().filter(step -> step.kind() == GrowthReplay.Kind.BUILT && step.level() >= 2).toList();
        assertThat(built.stream().filter(step -> !step.footpaths().isEmpty()).count()).isGreaterThanOrEqualTo(built.size() * 9L / 10);
    }

    @Test
    void the_same_world_and_site_grow_the_same_village() {
        var once = replay(HILLS, GrowthReplay.Goal.steps(25));
        var again = replay(HILLS, GrowthReplay.Goal.steps(25));

        assertThat(again.steps()).isEqualTo(once.steps());
        assertThat(again.ways()).isEqualTo(once.ways());
        assertThat(once.steps()).hasSize(25);
    }

    @Test
    void another_site_or_world_grows_another_village() {
        var here = replay(FLAT, GrowthReplay.Goal.steps(6));
        var elsewhere = GrowthReplay.replay(content, DESIGNS, VillageSite.at(new Position(320, 64, -96), Landscape.PLAINS), SEED, FLAT,
                List.of(), GrowthReplay.Goal.steps(6));
        var otherWorld = GrowthReplay.replay(content, DESIGNS, VillageSite.at(CENTER, Landscape.PLAINS), SEED + 1, FLAT, List.of(),
                GrowthReplay.Goal.steps(6));

        assertThat(elsewhere.steps()).extracting(GrowthReplay.Step::blueprint)
                .isNotEqualTo(here.steps().stream().map(GrowthReplay.Step::blueprint).toList());
        assertThat(otherWorld.steps()).extracting(GrowthReplay.Step::blueprint)
                .isNotEqualTo(here.steps().stream().map(GrowthReplay.Step::blueprint).toList());
    }

    @Test
    void a_village_on_hills_by_a_pond_walls_itself_and_builds_nothing_in_the_water() {
        var grown = replay(HILLS, GrowthReplay.Goal.level(4));

        assertThat(grown.stop()).isEqualTo(GrowthReplay.Stop.LEVEL);
        assertThat(grown.wall()).isNotEmpty();
        assertThat(grown.standing()).noneMatch(lot -> {
            for (int x = lot.origin().x(); x <= lot.maxX(); x++) {
                for (int z = lot.origin().z(); z <= lot.maxZ(); z++) {
                    if (HILLS.column(x, z).surface() == Terrain.Surface.WATER) {
                        return true;
                    }
                }
            }
            return false;
        });
    }

    @Test
    void a_village_born_with_its_founding_hall_grows_on_from_it() {
        var recipe = com.devscafe.citymustgrow.core.structure.FoundingHall.recipe(Landscape.PLAINS, SEED).orElseThrow();
        var blueprint = com.devscafe.citymustgrow.core.structure.Structures.emit(recipe.id()).orElseThrow().blueprint();
        var hall = new com.devscafe.citymustgrow.core.village.Lot(ResourceId.parse("citymustgrow:town_hall"),
                new Position(CENTER.x() - blueprint.width() / 2, 64, CENTER.z() - blueprint.depth() / 2), blueprint.width(),
                blueprint.depth());
        var grown = GrowthReplay.replay(content, DESIGNS, VillageSite.at(CENTER, Landscape.PLAINS), SEED, FLAT, List.of(),
                GrowthReplay.Goal.level(3), new GrowthProgram.Built(hall, recipe.id(), 0));
        System.out.println("born with its hall: " + grown.stop() + " " + grown.steps().size() + " tried " + grown.lastTried());
        assertThat(grown.stop()).isEqualTo(GrowthReplay.Stop.LEVEL);
        assertThat(grown.standing()).contains(hall);
        assertThat(grown.steps()).noneMatch(step -> step.building().equals(ResourceId.parse("citymustgrow:town_hall")));
    }

    /** The world's generation affords so many days of growth: a goal out of reach stops there, not at the last day there is. */
    @Test
    void a_goal_out_of_reach_stops_at_its_days() {
        // A capital needs two allies: with none it is out of reach.
        var grown = replay(FLAT, GrowthReplay.Goal.level(6).withDays(40));

        assertThat(grown.stop()).isIn(GrowthReplay.Stop.DAYS, GrowthReplay.Stop.STUCK);
        assertThat(grown.steps()).allMatch(step -> step.day() < 40);
        assertThat(GrowthReplay.Goal.level(3).withAllies(2).withDays(9)).isEqualTo(new GrowthReplay.Goal(Integer.MAX_VALUE, 3, 2, 9));
        assertThat(GrowthReplay.Goal.level(3).days()).isEqualTo(GrowthReplay.MOST_DAYS);
    }
}
