package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.naming.VillageNamer;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SettlementDetectorTest {

    private static final long WORLD_SEED = 42L;
    private static final long DIMENSION = 7L;

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final ManualGameClock clock = new ManualGameClock();
    private final SettlementDetector detector =
            new SettlementDetector(repository, clock, VillageNamer.defaults(), WORLD_SEED, DIMENSION);

    private static Settlement bell(int x, int z, int homes) {
        return new Settlement(new Position(x, 64, z), homes, homes + 1, Landscape.PLAINS);
    }

    @Test
    void a_bell_with_enough_homes_becomes_a_named_village() {
        clock.advance(1_000);

        List<Village> founded = detector.detect(List.of(bell(100, 200, 3)));

        assertThat(founded).singleElement().satisfies(village -> {
            assertThat(village.site().center()).isEqualTo(new Position(100, 64, 200));
            assertThat(village.site().landscape()).isEqualTo(Landscape.PLAINS);
            assertThat(village.name()).isNotBlank();
            assertThat(village.simulatedUntil()).isEqualTo(1_000);
        });
        assertThat(repository.all()).hasSize(1);
    }

    @Test
    void the_villagers_living_there_become_the_initial_population() {
        var founded = detector.detect(List.of(new Settlement(new Position(0, 64, 0), 4, 7, Landscape.DESERT)));

        assertThat(founded.getFirst().population()).isEqualTo(7);
    }

    @Test
    void a_village_found_in_the_world_starts_with_its_founding_stock() {
        var logs = ResourceId.parse("oak_log");
        var emerald = ResourceId.parse("emerald");
        var stocked = new SettlementDetector(new InMemoryVillageRepository(), clock, VillageNamer.defaults(), WORLD_SEED,
                DIMENSION, () -> Map.of(logs, 32L, emerald, 40L, ResourceId.parse("dirt"), 0L));

        var village = stocked.detect(List.of(bell(0, 0, 3))).getFirst();

        assertThat(village.stockpile().amount(logs)).isEqualTo(32);
        assertThat(village.stockpile().amount(emerald)).isEqualTo(40);
        assertThat(stocked.detect(List.of(bell(0, 0, 3)))).as("found once, stocked once").isEmpty();
        assertThat(village.stockpile().amount(logs)).isEqualTo(32);
    }

    @Test
    void founded_villages_know_their_homes() {
        assertThat(detector.detect(List.of(bell(0, 0, 6))).getFirst().homes()).isEqualTo(6);
    }

    @Test
    void rescanning_a_village_updates_its_homes_without_founding_again() {
        var village = detector.detect(List.of(bell(0, 0, 4))).getFirst();

        var again = detector.detect(List.of(bell(0, 0, 9)));

        assertThat(again).isEmpty();
        assertThat(repository.find(village.id())).hasValueSatisfying(v -> assertThat(v.homes()).isEqualTo(9));
    }

    @Test
    void villages_sharing_a_center_do_not_break_detection() {
        var founder = new VillageFounder(repository, clock, WORLD_SEED);
        var site = VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS);
        founder.found(new VillageId(new UUID(0, 1)), site, "A");
        founder.found(new VillageId(new UUID(0, 2)), site, "B");

        assertThat(detector.detect(List.of(bell(0, 0, 5)))).isEmpty();
        assertThat(repository.all()).extracting(Village::homes).containsExactly(5, 0);
    }

    @Test
    void a_bell_without_enough_homes_is_ignored() {
        assertThat(detector.detect(List.of(bell(0, 0, SettlementDetector.MIN_HOMES - 1)))).isEmpty();
        assertThat(repository.all()).isEmpty();
    }

    @Test
    void a_bell_inside_an_existing_village_is_not_a_new_village() {
        detector.detect(List.of(bell(0, 0, 5)));

        var again = detector.detect(List.of(bell(0, 0, 5), bell(SettlementDetector.MIN_SPACING - 1, 0, 5)));

        assertThat(again).isEmpty();
        assertThat(repository.all()).hasSize(1);
    }

    @Test
    void two_nearby_bells_in_the_same_scan_found_only_one_village() {
        var founded = detector.detect(List.of(bell(10, 0, 4), bell(0, 0, 4)));

        assertThat(founded).singleElement()
                .satisfies(village -> assertThat(village.site().center()).isEqualTo(new Position(0, 64, 0)));
    }

    @Test
    void distant_bells_found_separate_villages_with_different_names() {
        var founded = detector.detect(List.of(bell(0, 0, 4), bell(1_000, 0, 4)));

        assertThat(founded).hasSize(2);
        assertThat(founded.get(0).name()).isNotEqualTo(founded.get(1).name());
    }

    @Test
    void the_same_world_always_detects_the_same_village_identity_and_name() {
        var other = new SettlementDetector(new InMemoryVillageRepository(), clock, VillageNamer.defaults(),
                WORLD_SEED, DIMENSION);

        var a = detector.detect(List.of(bell(300, -50, 4))).getFirst();
        var b = other.detect(List.of(bell(300, -50, 4))).getFirst();

        assertThat(b.id()).isEqualTo(a.id());
        assertThat(b.name()).isEqualTo(a.name());
    }

    @Test
    void other_dimensions_get_other_identities_for_the_same_position() {
        var nether = new SettlementDetector(new InMemoryVillageRepository(), clock, VillageNamer.defaults(),
                WORLD_SEED, DIMENSION + 1);

        var a = detector.detect(List.of(bell(0, 0, 4))).getFirst();
        var b = nether.detect(List.of(bell(0, 0, 4))).getFirst();

        assertThat(b.id()).isNotEqualTo(a.id());
    }

    @Test
    void a_trading_hall_of_penned_villagers_is_not_a_village() {
        var hall = new Settlement(new Position(0, 64, 0), 6, 6, 0, Landscape.PLAINS);

        assertThat(detector.detect(List.of(hall))).isEmpty();
        assertThat(detector.whyNot(hall)).singleElement().asString().contains("penned villagers");
    }

    @Test
    void the_minimums_are_configurable() {
        var strict = new SettlementDetector(repository, clock, VillageNamer.defaults(), WORLD_SEED, DIMENSION)
                .withRules(() -> new DetectionRules(5, 2));

        assertThat(strict.detect(List.of(bell(0, 0, 4)))).isEmpty();
        assertThat(strict.whyNot(bell(0, 0, 4))).singleElement().asString().contains("only 4 beds");
        assertThat(strict.detect(List.of(bell(0, 0, 5)))).hasSize(1);
    }

    @Test
    void why_not_names_a_village_too_near_and_says_nothing_of_an_existing_one() {
        detector.detect(List.of(bell(0, 0, 3)));

        assertThat(detector.whyNot(bell(50, 0, 3))).singleElement().asString().contains("too close to");
        assertThat(detector.whyNot(bell(0, 0, 3))).isEmpty();
        assertThat(detector.whyNot(bell(500, 0, 3))).isEmpty();
    }

    @Test
    void two_villages_whose_centers_drew_together_are_merged_when_settlements_are_scanned() {
        var bread = ResourceId.parse("bread");
        var first = detector.detect(List.of(bell(0, 0, 3))).getFirst();
        var second = Village.found(new VillageId(new UUID(9, 9)), VillageSite.at(new Position(10, 64, 0), Landscape.PLAINS),
                "Vizinha", WORLD_SEED, 0);
        int before = first.population();
        second.stockpile().deposit(bread, 30);
        second.growPopulation(2);
        repository.save(second);

        detector.detect(List.of());

        assertThat(repository.all()).hasSize(1);
        var survivor = repository.all().getFirst();
        assertThat(survivor.stockpile().amount(bread)).isEqualTo(30);
        assertThat(survivor.population()).isEqualTo(before + 2);
    }
}
