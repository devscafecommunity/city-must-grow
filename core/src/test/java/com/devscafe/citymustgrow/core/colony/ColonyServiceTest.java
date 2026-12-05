package com.devscafe.citymustgrow.core.colony;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.BREAD;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.app.ColonyService;
import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.network.NetworkFixture;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Map;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class ColonyServiceTest {

    private static final long DAY = 24_000L;
    private static final long SEED = 7L;

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final ManualGameClock clock = new ManualGameClock();
    private final VillageNetwork network = new VillageNetwork();
    private final FakeProbe probe = new FakeProbe();
    private ColonySettings settings = ColonySettings.DEFAULT.withEnabled(true);
    private ToIntFunction<Village> cartographer = village -> 2;
    private ColonyService service = newService(network);

    private ColonyService newService(VillageNetwork over) {
        return new ColonyService(repository, NetworkFixture.store(over), clock, () -> settings,
                DefaultEconomy::create, probe, village -> cartographer.applyAsInt(village), village -> true, SEED);
    }

    /** A thriving village at (x, 64, 0), fed for far longer than any requirement. */
    private Village village(long id, int x) {
        var village = NetworkFixture.village(id, x, 20, Map.of(BREAD, 5_000L));
        repository.save(village);
        return village;
    }

    @Test
    void an_isolated_village_becomes_the_root_of_a_line() {
        var village = village(1, 0);

        service.step(0);

        assertThat(network.colonies().lineage(village.id())).hasValue(Lineage.rootedAt(village.id()));
    }

    @Test
    void a_village_with_a_neighbour_in_the_isolation_radius_has_no_line() {
        village(1, 0);
        var near = village(2, settings.isolationRadius() - 1);

        service.step(0);

        assertThat(network.colonies().lineage(near.id())).isEmpty();
        assertThat(network.colonies().state().lineages()).isEmpty();
    }

    @Test
    void a_never_visited_vanilla_village_in_reach_keeps_a_village_from_being_a_root() {
        var village = village(1, 0);
        probe.vanilla.add(new com.devscafe.citymustgrow.core.village.Position(300, 64, 300));

        service.step(0);

        assertThat(network.colonies().lineage(village.id())).isEmpty();
    }

    @Test
    void nothing_happens_while_colonization_is_off() {
        settings = ColonySettings.DEFAULT;
        var village = village(1, 0);

        service.step(100);

        assertThat(network.colonies().state()).isEqualTo(ColonyBook.State.EMPTY);
        assertThat(village.life().chronicle().entries()).isEmpty();
    }

    @Test
    void a_ready_root_searches_and_ends_with_a_proposal_in_its_log() {
        var village = village(1, 0);

        service.step(0); // enrolls
        service.step(0); // starts the search
        assertThat(network.colonies().process(village.id())).isPresent();
        for (int i = 0; i < 10 && service.proposal(village).isEmpty(); i++) {
            service.step(16);
        }

        var site = service.proposal(village).orElseThrow();
        assertThat(site.landscape()).isEqualTo(Landscape.PLAINS);
        assertThat(site.score()).isGreaterThanOrEqualTo(settings.requirements(0).minScore());
        assertThat(village.life().chronicle().entries()).extracting(entry -> entry.key())
                .containsExactly(ColonyService.SEARCH_BEGINS, ColonyService.SITE_FOUND);
        assertThat(service.verdict(village)).isEqualTo(Eligibility.Verdict.PROCESS_ACTIVE);
    }

    @Test
    void a_search_takes_a_few_candidates_a_step() {
        var village = village(1, 0);
        service.step(0);
        service.step(0);

        service.step(5);

        assertThat(network.colonies().process(village.id()).orElseThrow().next()).isEqualTo(5);
        assertThat(probe.columnReads).isPositive();
    }

    @Test
    void a_search_with_no_fit_site_fails_then_the_village_rests() {
        probe.nearby = new SiteProbe.Nearby(false, true, true, true);
        var village = village(1, 0);
        service.step(0);
        service.step(0);

        service.step(1_000);

        assertThat(network.colonies().process(village.id())).isEmpty();
        assertThat(village.life().chronicle().entries()).extracting(entry -> entry.key())
                .containsExactly(ColonyService.SEARCH_BEGINS, ColonyService.SEARCH_FAILED);
        assertThat(service.verdict(village)).isEqualTo(Eligibility.Verdict.COOLDOWN);
        clock.advance(settings.base().cooldownDays() * DAY);
        assertThat(service.verdict(village)).isEqualTo(Eligibility.Verdict.GO);
    }

    @Test
    void a_site_below_the_generation_minimum_is_not_proposed() {
        // Forces a minimum no site can reach: every candidate is judged, none is good enough.
        var demanding = new Requirements(14, 100, 2, 6, 10);
        settings = new ColonySettings(true, 512, 2, 8, 1024, 4, 2, 4, 6, demanding, settings.step(), settings.site(),
                32, 128, 480, 64);
        service = newService(network);
        var village = village(1, 0);
        service.step(0);
        service.step(0);

        service.step(1_000);

        assertThat(service.proposal(village)).isEmpty();
        assertThat(network.colonies().process(village.id())).isEmpty();
    }

    @Test
    void a_village_without_a_cartographer_of_level_two_does_not_search() {
        cartographer = village -> 1;
        var village = village(1, 0);

        service.step(0);
        service.step(0);

        assertThat(service.verdict(village)).isEqualTo(Eligibility.Verdict.NO_CARTOGRAPHER);
        assertThat(network.colonies().process(village.id())).isEmpty();
    }

    @Test
    void a_line_that_meets_another_village_stops_for_good_and_drops_its_search() {
        var village = village(1, 0);
        service.step(0);
        service.step(0);
        service.step(3);
        assertThat(network.colonies().process(village.id())).isPresent();

        var stranger = village(2, settings.isolationRadius() - 10);
        service.step(3);

        assertThat(network.colonies().contacted(village.id())).isTrue();
        assertThat(network.colonies().process(village.id())).isEmpty();
        assertThat(village.life().chronicle().entries()).extracting(entry -> entry.key()).contains(ColonyService.CONTACT);
        repository.remove(stranger.id());
        clock.advance(100 * DAY);
        service.step(10);
        assertThat(service.verdict(village)).isEqualTo(Eligibility.Verdict.CONTACTED);
    }

    @Test
    void a_colony_of_the_same_line_is_no_stranger() {
        var root = village(1, 0);
        service.step(0);
        var colony = village(2, 300);
        network.colonies().adopt(colony.id(), root.id());

        service.step(0);

        assertThat(network.colonies().contacted(root.id())).isFalse();
        assertThat(network.colonies().lineage(colony.id()).orElseThrow().letter()).isEqualTo("B");
    }

    @Test
    void the_lineage_budget_stops_a_line() {
        settings = new ColonySettings(true, 512, 2, 2, 1024, 40, 2, 4, 6, settings.base(), settings.step(),
                settings.site(), 32, 128, 480, 64);
        cartographer = village -> 0; // enrolled, but not yet searching
        service = newService(network);
        var root = village(1, 0);
        service.step(0);
        network.colonies().adopt(village(2, 300).id(), root.id());

        assertThat(service.verdict(root)).isEqualTo(Eligibility.Verdict.LINEAGE_FULL);
    }

    @Test
    void the_region_budget_counts_villages_of_any_line_in_the_region() {
        settings = new ColonySettings(true, 512, 2, 8, 1024, 2, 2, 4, 6, settings.base(), settings.step(),
                settings.site(), 32, 128, 480, 64);
        cartographer = village -> 0; // enrolled, but not yet searching
        service = newService(network);
        var root = village(1, 0);
        service.step(0);
        network.colonies().adopt(village(2, 300).id(), root.id());

        assertThat(service.verdict(root)).isEqualTo(Eligibility.Verdict.REGION_FULL);
    }

    @Test
    void a_search_resumes_after_a_restart_exactly_as_if_it_never_stopped() {
        var village = village(1, 0);
        service.step(0);
        service.step(0);
        service.step(7);
        var restarted = VillageNetwork.restore(network.snapshot());

        var after = newService(restarted);
        for (int i = 0; i < 10; i++) {
            after.step(16);
            service.step(16);
        }

        assertThat(restarted.colonies().state()).isEqualTo(network.colonies().state());
        assertThat(restarted.colonies().process(village.id()).orElseThrow().done()).isTrue();
    }

    @Test
    void a_dissolved_village_takes_its_lineage_with_it() {
        var village = village(1, 0);
        service.step(0);

        network.forget(village.id());

        assertThat(network.colonies().lineage(village.id())).isEmpty();
    }

    @Test
    void a_village_switched_off_does_not_colonize() {
        var off = new ColonyService(repository, NetworkFixture.store(network), clock, () -> settings,
                DefaultEconomy::create, probe, village -> 2, village -> false, SEED);
        var village = village(1, 0);

        off.step(10);

        assertThat(network.colonies().lineage(village.id())).isEmpty();
    }
}
