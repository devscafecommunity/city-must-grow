package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.StorehouseWorld;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StorehouseKeeperTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId OAK_LOG = ResourceId.parse("oak_log");
    private static final Position CENTER = new Position(0, 64, 0);
    private static final Position SPOT = new Position(2, 64, 0);

    /** A world with one possible chest spot. */
    private static final class FakeWorld implements StorehouseWorld {
        final TreeSet<String> chests = new TreeSet<>();
        boolean loaded = true;
        boolean spotFree = true;

        @Override
        public Optional<Position> findChestSpot(Position center) {
            return spotFree && loaded ? Optional.of(SPOT) : Optional.empty();
        }

        @Override
        public boolean placeChest(Position at) {
            return chests.add(at.toString());
        }

        @Override
        public Observation observe(Position chest) {
            if (!loaded) {
                return Observation.UNLOADED;
            }
            return chests.contains(chest.toString()) ? Observation.PRESENT : Observation.MISSING;
        }

        @Override
        public boolean isLog(ResourceId item) {
            return item.path().endsWith("_log");
        }
    }

    private final FakeWorld world = new FakeWorld();
    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final StorehouseKeeper keeper = new StorehouseKeeper(repository, world);
    private final Village village = Village.found(new VillageId(new UUID(0, 7)), VillageSite.at(CENTER, Landscape.PLAINS),
            "Armazém", 1L, 0L);

    @Test
    void a_village_with_two_logs_to_spare_builds_its_chest() {
        village.stockpile().deposit(OAK_LOG, 5);
        village.stockpile().deposit(BREAD, 40);

        keeper.keep(village);

        assertThat(village.storehouse().orElseThrow().chest()).isEqualTo(SPOT);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(5 - StorehouseKeeper.CHEST_COST_LOGS);
        assertThat(village.stockpile().amount(BREAD)).isEqualTo(40);
        assertThat(repository.find(village.id())).isPresent();
    }

    @Test
    void no_chest_without_logs_or_without_a_spot() {
        village.stockpile().deposit(OAK_LOG, 1);
        keeper.keep(village);
        assertThat(village.storehouse()).isEmpty();

        village.stockpile().deposit(OAK_LOG, 5);
        world.spotFree = false;
        keeper.keep(village);

        assertThat(village.storehouse()).isEmpty();
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(6);
    }

    @Test
    void a_chest_that_is_gone_is_forgotten_and_the_stock_stays() {
        village.stockpile().deposit(OAK_LOG, 2);
        village.stockpile().deposit(BREAD, 40);
        keeper.keep(village);
        world.chests.clear();

        keeper.keep(village);

        assertThat(village.storehouse()).isEmpty();
        assertThat(village.stockpile().amount(BREAD)).isEqualTo(40);
    }

    @Test
    void the_village_builds_another_chest_once_it_has_the_logs_again() {
        village.stockpile().deposit(OAK_LOG, 2);
        keeper.keep(village);
        world.chests.clear();
        keeper.keep(village);
        village.stockpile().deposit(OAK_LOG, 2);

        keeper.keep(village);

        assertThat(village.storehouse()).isPresent();
        assertThat(village.stockpile().amount(OAK_LOG)).isZero();
    }

    @Test
    void an_unloaded_chest_is_left_alone() {
        village.stockpile().deposit(OAK_LOG, 2);
        keeper.keep(village);
        world.loaded = false;
        world.chests.clear();

        keeper.keep(village);

        assertThat(village.storehouse()).isPresent();
    }
}
