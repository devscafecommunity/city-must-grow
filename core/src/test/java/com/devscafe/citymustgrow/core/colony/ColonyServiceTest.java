package com.devscafe.citymustgrow.core.colony;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.BREAD;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.COBBLE;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.LOG;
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
    private ColonySettings settings = quiet(ColonySettings.DEFAULT.withEnabled(true), 0);
    private ToIntFunction<Village> cartographer = village -> 2;
    private ColonyService service = newService(network);

    /** The settings with the chance of disaster on the road set to {@code permille}. */
    private static ColonySettings quiet(ColonySettings base, int permille) {
        return new ColonySettings(base.enabled(), base.isolationRadius(), base.rampStartGeneration(), base.lineageBudget(),
                base.regionSize(), base.regionBudget(), base.maxChildren(), base.settlers(), base.originMinimum(),
                base.base(), base.step(), base.site(), base.spacing(), base.minDistance(), base.maxDistance(),
                base.maxCandidates(), base.composition(), permille, base.minLots(), base.shiftRadius(), base.shiftStep(),
                base.returnAfterDays());
    }

    private ColonyService newService(VillageNetwork over) {
        return new ColonyService(repository, NetworkFixture.store(over), clock, () -> settings,
                DefaultEconomy::create, probe, village -> cartographer.applyAsInt(village), village -> true, SEED);
    }

    /** A thriving village at (x, 64, 0), fed for far longer than any requirement. */
    private Village village(long id, int x) {
        var village = NetworkFixture.village(id, x, 20, Map.of(BREAD, 5_000L, LOG, 100L, COBBLE, 100L));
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
    void a_search_waits_without_a_cartographer_and_goes_on_when_one_is_back() {
        var village = village(1, 0);
        service.step(0);
        service.step(0);
        service.step(5);
        cartographer = v -> 0; // the cartographer dies

        service.step(16);
        service.step(16);

        assertThat(network.colonies().process(village.id()).orElseThrow().next()).isEqualTo(5);
        cartographer = v -> 2;
        service.step(5);
        assertThat(network.colonies().process(village.id()).orElseThrow().next()).isEqualTo(10);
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
        for (int i = 0; i < 3; i++) { // 7 + 3 * 16 candidates: still searching
            after.step(16);
            service.step(16);
        }

        assertThat(restarted.colonies().state()).isEqualTo(network.colonies().state());
        assertThat(restarted.colonies().process(village.id()).orElseThrow().done()).isFalse();
    }

    @Test
    void a_dissolved_village_takes_its_lineage_with_it() {
        var village = village(1, 0);
        service.step(0);

        network.forget(village.id());

        assertThat(network.colonies().lineage(village.id())).isEmpty();
    }

    @Test
    void the_phase_follows_the_attempt_from_enrolment_to_the_founded_colony() {
        var village = village(1, 0);
        assertThat(service.phase(village)).isEqualTo(ColonyService.Phase.IDLE);
        service.step(0);
        service.step(0);
        assertThat(service.phase(village)).isEqualTo(ColonyService.Phase.SEARCHING);
        for (int i = 0; i < 10 && service.proposal(village).isEmpty(); i++) {
            service.step(16);
        }
        assertThat(service.phase(village)).isEqualTo(ColonyService.Phase.READY);
        service.step(0);
        assertThat(service.phase(village)).isEqualTo(ColonyService.Phase.IN_TRANSIT);
        var trip = network.colonies().expedition(village.id()).orElseThrow();
        clock.advance((trip.arrivalDay() - trip.departureDay()) * DAY);
        service.step(0);
        var colony = repository.all().stream().filter(v -> !v.id().equals(village.id())).findFirst().orElseThrow();
        assertThat(service.phase(colony)).isEqualTo(ColonyService.Phase.FOUNDED);
    }

    @Test
    void force_starts_a_search_even_when_the_village_is_not_ready() {
        var village = village(1, 0);
        village.stockpile().tryWithdraw(LOG, 100); // no kit: the verdict says no

        assertThat(service.force(village)).isTrue();

        assertThat(network.colonies().process(village.id())).isPresent();
        assertThat(service.force(village)).as("already searching").isFalse();
    }

    @Test
    void a_world_that_holds_its_colonies_stops_new_searches() {
        settings = settings.withPace(new ColonySettings.Pace(0, 0, 0, 5));
        var village = village(1, 0);
        service.step(0);

        assertThat(service.verdict(village)).isEqualTo(Eligibility.Verdict.WORLD_FULL);
    }

    @Test
    void sites_near_the_spawn_are_not_proposed() {
        settings = settings.withPace(new ColonySettings.Pace(32, 100_000, 0, 5));
        service.awayFrom(() -> java.util.Optional.of(new com.devscafe.citymustgrow.core.village.Position(0, 64, 0)));
        var village = village(1, 0);
        service.step(0);
        service.step(0);
        for (int i = 0; i < 40 && network.colonies().process(village.id()).isPresent(); i++) {
            service.step(16);
        }

        assertThat(service.proposal(village)).isEmpty();
        assertThat(network.colonies().process(village.id())).isEmpty(); // the search ended with nothing
    }

    @Test
    void the_origin_feeds_a_new_colony_while_the_agreement_lasts() {
        var origin = village(1, 0);
        var colony = village(2, 600);
        network.colonies().enroll(origin.id());
        network.colonies().adopt(colony.id(), origin.id());
        long day = clock.gameTime() / DAY;
        network.colonies().supportUntil(colony.id(), day + 1);
        long before = colony.stockpile().amount(BREAD);

        service.step(0);

        assertThat(colony.stockpile().amount(BREAD)).isGreaterThan(before);
        assertThat(origin.stockpile().amount(BREAD)).isLessThan(5_000L);
        clock.advance(3 * DAY);
        long after = colony.stockpile().amount(BREAD);
        service.step(0);
        assertThat(colony.stockpile().amount(BREAD)).isEqualTo(after);
    }

    @Test
    void a_village_switched_off_does_not_colonize() {
        var off = new ColonyService(repository, NetworkFixture.store(network), clock, () -> settings,
                DefaultEconomy::create, probe, village -> 2, village -> false, SEED);
        var village = village(1, 0);

        off.step(10);

        assertThat(network.colonies().lineage(village.id())).isEmpty();
    }

    /** Steps until the village's expedition is on the road. */
    private Expedition launched(Village village) {
        service.step(0);
        for (int i = 0; i < 10 && network.colonies().expedition(village.id()).isEmpty(); i++) {
            service.step(16);
        }
        return network.colonies().expedition(village.id()).orElseThrow();
    }

    private static long goods(Village village) {
        return village.stockpile().snapshot().values().stream().mapToLong(Long::longValue).sum();
    }

    @Test
    void a_proposal_sets_out_and_the_origin_pays_in_people_and_stock() {
        var village = village(1, 0);
        long before = goods(village);

        var trip = launched(village);

        assertThat(trip.people()).isEqualTo(settings.people());
        assertThat(village.population()).isEqualTo(20 - settings.people());
        assertThat(trip.kit()).containsKeys(LOG, COBBLE);
        assertThat(trip.kit().get(LOG)).isEqualTo(settings.composition().materials().get(LOG));
        assertThat(goods(village) + trip.kit().values().stream().mapToLong(Long::longValue).sum()).isEqualTo(before);
        assertThat(village.stockpile().amount(LOG)).isEqualTo(100 - trip.kit().get(LOG));
        assertThat(trip.llamas()).isEqualTo(settings.composition().llamas());
        assertThat(trip.arrivalDay() - trip.departureDay()).isBetween(1L, 2L);
        assertThat(network.colonies().process(village.id())).isEmpty();
        assertThat(service.verdict(village)).isEqualTo(Eligibility.Verdict.PROCESS_ACTIVE);
        assertThat(village.life().chronicle().entries()).extracting(e -> e.key()).contains(ColonyService.DEPARTS);
    }

    @Test
    void food_for_the_trip_is_in_the_kit() {
        var village = village(1, 0);
        var diet = DefaultEconomy.create().diet();

        var trip = launched(village);

        long points = trip.kit().entrySet().stream().filter(e -> diet.nutrition().containsKey(e.getKey()))
                .mapToLong(e -> e.getValue() * diet.nutrition().get(e.getKey())).sum();
        assertThat(points).isGreaterThanOrEqualTo(diet.dailyNeed(trip.people()) * settings.composition().foodDays());
    }

    @Test
    void a_village_without_the_kit_does_not_search() {
        var village = village(1, 0);
        village.stockpile().tryWithdraw(LOG, 100);
        service.step(0);

        assertThat(service.verdict(village)).isEqualTo(Eligibility.Verdict.TOO_LITTLE_KIT);
    }

    @Test
    void on_arrival_the_colony_is_founded_as_data_with_its_lineage_people_and_kit() {
        var origin = village(1, 0);
        var trip = launched(origin);
        service.step(0);
        assertThat(repository.all()).hasSize(1); // still on the road

        clock.advance((trip.arrivalDay() - trip.departureDay()) * DAY);
        service.step(0);

        var colony = repository.all().stream().filter(v -> !v.id().equals(origin.id())).findFirst().orElseThrow();
        assertThat(colony.site().center()).isEqualTo(trip.site().center());
        assertThat(colony.population()).isEqualTo(trip.people());
        trip.kit().forEach((good, n) -> assertThat(colony.stockpile().amount(good)).isEqualTo(n));
        var lineage = network.colonies().lineage(colony.id()).orElseThrow();
        assertThat(lineage.letter()).isEqualTo("B");
        assertThat(lineage.parent()).contains(origin.id());
        assertThat(lineage.root()).isEqualTo(origin.id());
        assertThat(network.colonies().waiting()).extracting(w -> w.village()).containsExactly(colony.id());
        assertThat(network.colonies().expedition(origin.id())).isEmpty();
        assertThat(network.colonies().lastSearch(origin.id())).isPresent();
        assertThat(origin.life().chronicle().entries()).extracting(e -> e.key()).contains(ColonyService.ARRIVED);
        assertThat(colony.life().chronicle().entries()).extracting(e -> e.key()).contains(ColonyService.FOUNDED);
        assertThat(colony.name()).isNotBlank();
        assertThat(service.verdict(origin)).isEqualTo(Eligibility.Verdict.COOLDOWN);
    }

    @Test
    void people_and_kit_are_conserved_across_the_whole_trip() {
        var origin = village(1, 0);
        long goods = goods(origin);
        long people = origin.population();

        var trip = launched(origin);
        clock.advance(3 * DAY);
        service.step(0);

        long afterGoods = repository.all().stream().mapToLong(ColonyServiceTest::goods).sum();
        long afterPeople = repository.all().stream().mapToLong(Village::population).sum();
        assertThat(afterGoods).isEqualTo(goods);
        assertThat(afterPeople).isEqualTo(people);
        assertThat(trip.people()).isPositive();
    }

    @Test
    void disaster_on_the_road_costs_people_and_kit_and_is_recorded() {
        settings = quiet(settings, 1000);
        service = newService(network);
        var origin = village(1, 0);
        var trip = launched(origin);

        clock.advance(3 * DAY);
        service.step(0);

        var colony = repository.all().stream().filter(v -> !v.id().equals(origin.id())).findFirst();
        if (colony.isEmpty()) { // everybody lost
            assertThat(origin.life().chronicle().entries()).extracting(e -> e.key()).contains(ColonyService.LOST);
            assertThat(network.colonies().rejected(origin.id())).containsExactly(trip.site().center());
        } else { // half of them made it, with half the kit
            assertThat(colony.get().population()).isEqualTo(trip.people() / 2);
            trip.kit().forEach((good, n) -> assertThat(colony.get().stockpile().amount(good)).isEqualTo(n / 2));
        }
        assertThat(network.colonies().expedition(origin.id())).isEmpty();
    }

    @Test
    void the_same_road_has_the_same_fate_every_time() {
        settings = quiet(settings, 500);
        var outcomes = new java.util.HashSet<Integer>();
        for (int run = 0; run < 2; run++) {
            var again = new InMemoryVillageRepository();
            var net = new VillageNetwork();
            var origin = NetworkFixture.village(1, 0, 20, Map.of(BREAD, 5_000L, LOG, 100L, COBBLE, 100L));
            again.save(origin);
            var svc = new ColonyService(again, NetworkFixture.store(net), clock, () -> settings, DefaultEconomy::create,
                    probe, v -> 2, v -> true, SEED);
            svc.step(0);
            for (int i = 0; i < 10; i++) {
                svc.step(16);
            }
            clock.advance(3 * DAY);
            svc.step(0);
            outcomes.add(again.all().stream().mapToInt(Village::population).sum() * 1000 + again.all().size());
            clock.advance(-3 * DAY);
        }
        assertThat(outcomes).hasSize(1);
    }

    @Test
    void an_expedition_on_the_road_arrives_even_if_its_line_makes_contact() {
        var origin = village(1, 0);
        var trip = launched(origin);

        village(2, settings.isolationRadius() - 10);
        clock.advance(3 * DAY);
        service.step(0);

        assertThat(network.colonies().contacted(origin.id())).isTrue();
        assertThat(repository.all().stream().anyMatch(v -> v.site().center().equals(trip.site().center()))).isTrue();
        assertThat(network.colonies().process(origin.id())).isEmpty();
    }

    @Test
    void a_colony_whose_origin_is_gone_becomes_the_root_of_its_own_line() {
        var origin = village(1, 0);
        launched(origin);
        repository.remove(origin.id());
        network.forget(origin.id());

        clock.advance(3 * DAY);
        service.step(0);

        var colony = repository.all().get(0);
        assertThat(network.colonies().lineage(colony.id()).orElseThrow().generation()).isZero();
    }

    @Test
    void a_site_proposed_after_a_disaster_is_not_proposed_again() {
        settings = quiet(settings, 1000);
        service = newService(network);
        var origin = village(1, 0);
        var trip = launched(origin);
        clock.advance(3 * DAY);
        service.step(0);
        // Whatever the outcome, only a lost expedition rejects its site; make sure the next search skips rejected ones.
        network.colonies().reject(origin.id(), trip.site().center());
        clock.advance(100 * DAY);
        origin.growPopulation(20);
        origin.stockpile().deposit(BREAD, 5_000);
        origin.stockpile().deposit(LOG, 100);
        origin.stockpile().deposit(COBBLE, 100);
        settings = quiet(settings, 0);
        service = newService(network);

        for (int i = 0; i < 12; i++) {
            service.step(16);
        }

        var next = network.colonies().expedition(origin.id());
        assertThat(next).isPresent();
        assertThat(next.get().site().center().horizontalDistanceSquared(trip.site().center()))
                .isGreaterThanOrEqualTo((long) settings.site().minVillageDistance() * settings.site().minVillageDistance());
    }
}
