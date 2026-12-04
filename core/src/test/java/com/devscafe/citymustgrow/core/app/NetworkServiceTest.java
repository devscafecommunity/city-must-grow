package com.devscafe.citymustgrow.core.app;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.BREAD;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.COBBLE;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.ECONOMY;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.LOG;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.SETTINGS;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.NetworkFixture;
import com.devscafe.citymustgrow.core.network.NetworkStore;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
import com.devscafe.citymustgrow.core.rules.DefaultRules;
import com.devscafe.citymustgrow.core.sim.StandardSystems;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Map;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

class NetworkServiceTest {

    private static final long DAY = VillageSimulator.TICKS_PER_DAY;

    /** A world of three villages: a granary, a hungry hamlet next to it and a quarry farther on. */
    private static final class World {
        final InMemoryVillageRepository repository = new InMemoryVillageRepository();
        final ManualGameClock clock = new ManualGameClock();
        final VillageNetwork network = new VillageNetwork();
        final VillageSimulator simulator;
        final NetworkStore store = NetworkFixture.store(network);
        final NetworkService service;
        final SimulationService simulation;

        World() {
            this(ECONOMY);
        }

        World(Economy economy) {
            simulator = new VillageSimulator(StandardSystems.of(economy, DefaultRules.book()), 10_000);
            service = new NetworkService(repository, store, clock, () -> simulator, () -> economy, SETTINGS, village -> { });
            simulation = new SimulationService(repository, clock, () -> simulator);
            repository.save(NetworkFixture.village(1, 0, 4, Map.of(BREAD, 400L, LOG, 300L)));
            repository.save(NetworkFixture.village(2, 300, 14, Map.of()));
            repository.save(NetworkFixture.village(3, 700, 3, Map.of(COBBLE, 500L, BREAD, 30L)));
        }

        Village find(long idBits) {
            return repository.all().stream().filter(v -> v.name().equals("V" + idBits)).findFirst().orElseThrow();
        }

        List<Object> state() {
            return List.of(repository.all().stream().map(Village::snapshot).toList(), network.snapshot());
        }
    }

    @Property(tries = 40)
    void offline_catch_up_in_one_jump_equals_any_sequence_of_partial_updates(
            @ForAll @Size(max = 12) List<@IntRange(min = 0, max = 60_000) Integer> steps) {
        var stepped = new World();
        var jumped = new World();
        stepped.service.advance();
        jumped.service.advance();

        for (int step : steps) {
            stepped.clock.advance(step);
            stepped.service.advance();
            for (int i = 0; i < 3; i++) {
                stepped.simulation.advanceNext();
            }
        }
        jumped.clock.advance(steps.stream().mapToLong(Integer::longValue).sum());
        jumped.service.advance();
        for (int i = 0; i < 3; i++) {
            jumped.simulation.advanceNext();
        }

        assertThat(stepped.state()).isEqualTo(jumped.state());
    }

    @Test
    void the_same_world_has_the_same_history() {
        var one = new World();
        var other = new World();
        for (var world : List.of(one, other)) {
            world.service.advance();
            world.clock.advance(30 * DAY);
            world.service.advance();
        }

        assertThat(one.state()).isEqualTo(other.state());
    }

    @Test
    void goods_flow_along_the_network_while_the_villages_live_their_days() {
        var world = new World();
        world.service.advance();
        world.clock.advance(3 * DAY);
        world.service.advance();

        assertThat(world.network.affinity(Link.between(world.find(1).id(), world.find(2).id()))).isPositive();
        assertThat(world.find(1).simulatedUntil()).isEqualTo(3 * DAY);
        assertThat(world.find(2).stockpile().amount(LOG)).isPositive();
    }

    @Test
    void in_a_land_without_farmers_the_granary_keeps_the_hamlet_alive() {
        var noFarmers = new Economy(ECONOMY.jobs().stream().filter(job -> !job.job().equals(DefaultEconomy.FARMER)).toList(),
                ECONOMY.diet());
        var traded = new World(noFarmers);
        var alone = new World(noFarmers);
        alone.repository.remove(alone.find(1).id());
        for (var world : List.of(traded, alone)) {
            world.service.advance();
            world.clock.advance(10 * DAY);
            world.service.advance();
        }

        assertThat(alone.find(2).population()).isLessThan(14);
        assertThat(traded.find(2).population()).isGreaterThan(alone.find(2).population());
    }

    @Test
    void a_new_network_starts_today_instead_of_replaying_history() {
        var world = new World();
        world.clock.advance(50 * DAY + 10);

        world.service.advance();

        assertThat(world.network.nextDay()).isEqualTo(50);
        assertThat(world.find(1).simulatedUntil()).isZero();
    }

    @Test
    void catch_up_is_capped_like_the_village_simulation() {
        var world = new World();
        world.service.advance();
        world.clock.advance((SETTINGS.maxCatchUpDays() + 40) * DAY);

        assertThat(world.service.advance()).isEqualTo(SETTINGS.maxCatchUpDays());
        assertThat(world.network.nextDay()).isEqualTo(SETTINGS.maxCatchUpDays() + 40);
    }

    @Test
    void trading_on_demand_sends_today_without_moving_the_network_clock() {
        var world = new World();
        world.service.advance();

        int sent = world.service.tradeNow(world.find(1).id());

        assertThat(sent).isPositive();
        assertThat(world.network.caravans()).allSatisfy(caravan -> assertThat(caravan.from()).isEqualTo(world.find(1).id()));
        assertThat(world.network.nextDay()).isZero();
    }

    @Test
    void caravans_can_be_made_to_arrive_at_once_for_testing() {
        var world = new World();
        world.service.advance();
        var granary = world.find(1);
        long breadBefore = granary.stockpile().amount(BREAD) + world.find(2).stockpile().amount(BREAD);
        world.service.tradeNow(granary.id());

        int arrived = world.service.arriveNow(world.find(2).id());

        assertThat(arrived).isPositive();
        assertThat(world.network.caravans()).isEmpty();
        assertThat(world.find(2).stockpile().amount(BREAD)).isPositive();
        assertThat(granary.stockpile().amount(BREAD) + world.find(2).stockpile().amount(BREAD)).isEqualTo(breadBefore);
        assertThat(world.network.affinity(Link.between(granary.id(), world.find(2).id()))).isEqualTo(1);
    }

    @Test
    void forgotten_villages_leave_no_relations_or_caravans_behind() {
        var world = new World();
        world.service.advance();
        world.clock.advance(2 * DAY);
        world.service.advance();
        world.service.tradeNow(world.find(1).id());
        var gone = world.find(2).id();

        world.network.forget(gone);

        assertThat(world.network.caravans()).noneMatch(caravan -> caravan.involves(gone));
        assertThat(world.network.snapshot().affinity().keySet()).noneMatch(link -> link.involves(gone));
    }
}
