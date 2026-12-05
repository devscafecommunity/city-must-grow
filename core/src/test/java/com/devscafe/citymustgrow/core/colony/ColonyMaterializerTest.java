package com.devscafe.citymustgrow.core.colony;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.BREAD;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.LOG;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.app.ColonyMaterializer;
import com.devscafe.citymustgrow.core.network.NetworkFixture;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.BiPredicate;
import org.junit.jupiter.api.Test;

class ColonyMaterializerTest {

    private static final long DAY = 24_000L;
    private static final Position SITE = new Position(1_000, 64, 1_000);

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final ManualGameClock clock = new ManualGameClock();
    private final VillageNetwork network = new VillageNetwork();
    private final ColonySettings settings = ColonySettings.DEFAULT.withEnabled(true);

    private boolean loaded = true;
    private BiPredicate<Integer, Integer> blocked = (x, z) -> false;
    private final List<Position> bells = new ArrayList<>();

    private final SiteGround ground = new SiteGround() {
        @Override
        public boolean loaded(Position center) {
            return loaded;
        }

        @Override
        public Terrain terrain() {
            return (x, z) -> new Terrain.Column(64, blocked.test(x, z) ? Terrain.Surface.BLOCKED : Terrain.Surface.BUILDABLE);
        }

        @Override
        public Position anchor(Position center) {
            bells.add(center);
            return new Position(center.x(), 65, center.z());
        }
    };

    private final ColonyMaterializer materializer = new ColonyMaterializer(repository,
            NetworkFixture.store(network), clock, () -> settings, ground);

    private Village origin;
    private Village colony;

    private void found() {
        origin = NetworkFixture.village(1, 0, 20, Map.of(BREAD, 100L));
        colony = Village.found(new VillageId(new UUID(9, 9)), VillageSite.at(SITE, Landscape.PLAINS), "Newtown", 1L, 0L);
        colony.growPopulation(5);
        colony.stockpile().deposit(LOG, 32);
        repository.save(origin);
        repository.save(colony);
        network.colonies().enroll(origin.id());
        network.colonies().adopt(colony.id(), origin.id());
        network.colonies().settle(new Settled(colony.id(), origin.id(), OptionalLong.empty()));
    }

    private void steps(int count) {
        for (int i = 0; i < count; i++) {
            materializer.step();
        }
    }

    @Test
    void a_colony_waits_while_its_chunks_are_not_loaded() {
        found();
        loaded = false;

        steps(5);

        assertThat(network.colonies().waiting()).hasSize(1);
        assertThat(bells).isEmpty();
        assertThat(colony.site().center()).isEqualTo(SITE);
    }

    @Test
    void open_land_gets_its_bell_and_the_colony_is_built() {
        found();

        steps(1);

        assertThat(bells).containsExactly(SITE);
        assertThat(colony.site().center()).isEqualTo(new Position(SITE.x(), 65, SITE.z()));
        assertThat(network.colonies().waiting()).isEmpty();
        assertThat(colony.life().chronicle().entries()).extracting(e -> e.key()).contains(ColonyMaterializer.BUILT);
        assertThat(network.colonies().lineage(colony.id())).isPresent();
    }

    @Test
    void a_built_colony_gets_a_road_worthy_route_to_its_mother_and_her_support() {
        found();

        steps(1);

        var link = com.devscafe.citymustgrow.core.network.Link.between(origin.id(), colony.id());
        assertThat(network.affinity(link)).isGreaterThanOrEqualTo(
                com.devscafe.citymustgrow.core.network.NetworkSettings.defaults().roadAffinity());
        assertThat(network.colonies().supportEnds(colony.id())).isPresent();
    }

    @Test
    void land_in_use_moves_the_center_to_land_that_fits() {
        found();
        blocked = (x, z) -> Math.abs(x - SITE.x()) <= 60 && Math.abs(z - SITE.z()) <= 60;

        steps(60);

        assertThat(network.colonies().waiting()).isEmpty();
        assertThat(bells).hasSize(1);
        assertThat(bells.get(0)).isNotEqualTo(SITE);
        assertThat(Math.sqrt(bells.get(0).horizontalDistanceSquared(SITE))).isLessThanOrEqualTo(settings.shiftRadius() * 1.5);
    }

    @Test
    void land_that_never_fits_fails_after_the_deadline_and_everybody_goes_home() {
        found();
        blocked = (x, z) -> true;
        int people = colony.population();
        long bread = origin.stockpile().amount(BREAD);

        steps(60); // every place tried: failing, but waiting
        assertThat(repository.find(colony.id())).isPresent();
        assertThat(network.colonies().settled(colony.id()).orElseThrow().failingSince()).isPresent();
        clock.advance(settings.returnAfterDays() * DAY);
        steps(60);

        assertThat(repository.find(colony.id())).isEmpty();
        assertThat(network.colonies().waiting()).isEmpty();
        assertThat(network.colonies().lineage(colony.id())).isEmpty();
        assertThat(origin.population()).isEqualTo(20 + people);
        assertThat(origin.stockpile().amount(LOG)).isEqualTo(16); // half of the kit is lost
        assertThat(origin.stockpile().amount(BREAD)).isEqualTo(bread);
        assertThat(network.colonies().rejected(origin.id())).containsExactly(SITE);
        assertThat(origin.life().chronicle().entries()).extracting(e -> e.key()).contains(ColonyMaterializer.RETURNED);
        assertThat(bells).isEmpty();
    }

    @Test
    void land_freed_before_the_deadline_is_built_after_all() {
        found();
        blocked = (x, z) -> true;
        steps(60);
        blocked = (x, z) -> false;
        clock.advance(DAY);

        steps(1);

        assertThat(bells).hasSize(1);
        assertThat(network.colonies().waiting()).isEmpty();
        assertThat(repository.find(colony.id())).isPresent();
    }

    @Test
    void a_colony_that_vanished_is_dropped_from_the_waiting_list() {
        found();
        repository.remove(colony.id());

        steps(1);

        assertThat(network.colonies().waiting()).isEmpty();
    }
}
