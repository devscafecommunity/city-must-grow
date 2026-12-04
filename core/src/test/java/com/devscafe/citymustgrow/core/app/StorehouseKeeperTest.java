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
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StorehouseKeeperTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId OAK_LOG = ResourceId.parse("oak_log");
    private static final Position CENTER = new Position(0, 64, 0);
    private static final Position SPOT = new Position(2, 64, 0);

    /** A world with one possible chest spot; chests are maps of goods. */
    private static final class FakeWorld implements StorehouseWorld {
        final Map<Position, Map<ResourceId, Long>> chests = new HashMap<>();
        boolean loaded = true;
        boolean inUse;
        boolean spotFree = true;

        @Override
        public Optional<Position> findChestSpot(Position center) {
            return spotFree && loaded ? Optional.of(SPOT) : Optional.empty();
        }

        @Override
        public boolean placeChest(Position at) {
            chests.put(at, new HashMap<>());
            return true;
        }

        @Override
        public Observation observe(Position chest) {
            if (!loaded) {
                return new Unloaded();
            }
            if (!chests.containsKey(chest)) {
                return new Missing();
            }
            return inUse ? new InUse() : new Present(Map.copyOf(chests.get(chest)), 27);
        }

        @Override
        public void show(Position chest, Map<ResourceId, Long> display) {
            chests.put(chest, new HashMap<>(display));
        }

        @Override
        public boolean isLog(ResourceId item) {
            return item.path().endsWith("_log");
        }

        @Override
        public int stackSize(ResourceId item) {
            return 64;
        }
    }

    private final FakeWorld world = new FakeWorld();
    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final StorehouseKeeper keeper = new StorehouseKeeper(repository, world);
    private final Village village = Village.found(new VillageId(new UUID(0, 7)), VillageSite.at(CENTER, Landscape.PLAINS),
            "Armazem", 1L, 0L);

    @Test
    void builds_a_chest_with_two_logs_and_shows_the_stock_in_it() {
        village.stockpile().deposit(OAK_LOG, 5);
        village.stockpile().deposit(BREAD, 10);

        keeper.keep(village);

        assertThat(village.storehouse()).hasValueSatisfying(storehouse -> assertThat(storehouse.chest()).isEqualTo(SPOT));
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(3);
        assertThat(world.chests.get(SPOT)).containsExactlyInAnyOrderEntriesOf(Map.of(OAK_LOG, 3L, BREAD, 10L));
    }

    @Test
    void no_chest_without_wood_to_build_it() {
        village.stockpile().deposit(BREAD, 10);
        village.stockpile().deposit(OAK_LOG, 1);

        keeper.keep(village);

        assertThat(village.storehouse()).isEmpty();
        assertThat(world.chests).isEmpty();
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(1);
    }

    @Test
    void no_chest_and_no_cost_when_there_is_no_room_for_it() {
        village.stockpile().deposit(OAK_LOG, 5);
        world.spotFree = false;

        keeper.keep(village);

        assertThat(village.storehouse()).isEmpty();
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(5);
    }

    @Test
    void player_takes_and_gifts_are_applied_to_the_stock() {
        village.stockpile().deposit(OAK_LOG, 2);
        village.stockpile().deposit(BREAD, 10);
        keeper.keep(village);

        world.chests.get(SPOT).put(BREAD, 7L);
        world.chests.get(SPOT).put(ResourceId.parse("cobblestone"), 12L);
        keeper.keep(village);

        assertThat(village.stockpile().amount(BREAD)).isEqualTo(7);
        assertThat(village.stockpile().amount(ResourceId.parse("cobblestone"))).isEqualTo(12);
    }

    @Test
    void a_chest_in_use_or_unloaded_is_left_alone() {
        village.stockpile().deposit(OAK_LOG, 2);
        village.stockpile().deposit(BREAD, 10);
        keeper.keep(village);
        world.chests.get(SPOT).put(BREAD, 1L);

        world.inUse = true;
        keeper.keep(village);
        world.inUse = false;
        world.loaded = false;
        keeper.keep(village);

        assertThat(village.stockpile().amount(BREAD)).isEqualTo(10);
        assertThat(village.storehouse()).isPresent();
    }

    @Test
    void a_broken_chest_takes_its_contents_with_it() {
        village.stockpile().deposit(OAK_LOG, 2);
        village.stockpile().deposit(BREAD, 10);
        keeper.keep(village);

        world.chests.remove(SPOT);
        keeper.keep(village);

        assertThat(village.stockpile().amount(BREAD)).isZero();
        assertThat(village.storehouse()).isEmpty();
    }

    @Test
    void keeping_saves_the_village() {
        village.stockpile().deposit(OAK_LOG, 2);

        keeper.keep(village);

        assertThat(repository.find(village.id())).containsSame(village);
    }

    @Test
    void settling_without_a_chest_neither_builds_one_nor_blocks() {
        village.stockpile().deposit(OAK_LOG, 5);

        assertThat(keeper.settle(village)).isTrue();
        assertThat(village.storehouse()).isEmpty();
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(5);
    }

    @Test
    void settling_applies_takes_at_once_and_shows_the_stock_left() {
        village.stockpile().deposit(OAK_LOG, 2);
        village.stockpile().deposit(BREAD, 10);
        keeper.keep(village);
        world.chests.get(SPOT).put(BREAD, 7L);

        assertThat(keeper.settle(village)).isTrue();
        assertThat(village.stockpile().amount(BREAD)).isEqualTo(7);

        village.stockpile().withdrawUpTo(BREAD, 5);
        assertThat(keeper.settle(village)).isTrue();
        assertThat(world.chests.get(SPOT)).containsEntry(BREAD, 2L);
    }

    @Test
    void a_chest_in_use_or_unloaded_cannot_be_settled() {
        village.stockpile().deposit(OAK_LOG, 2);
        keeper.keep(village);

        world.inUse = true;
        assertThat(keeper.settle(village)).isFalse();
        world.inUse = false;
        world.loaded = false;
        assertThat(keeper.settle(village)).isFalse();
    }
}
