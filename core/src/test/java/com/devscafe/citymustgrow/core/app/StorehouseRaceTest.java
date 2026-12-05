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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Property tests (random sequences) for the warehouse mirror: whatever players and the village do
 * between two reconciliations, the stockpile and the chest's physical content stay consistent.
 */
class StorehouseRaceTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final ResourceId OAK_LOG = ResourceId.parse("oak_log");
    private static final Position SPOT = new Position(2, 64, 0);

    private static final class World implements StorehouseWorld {
        final Map<Position, Map<ResourceId, Long>> chests = new LinkedHashMap<>();

        @Override
        public Optional<Position> findChestSpot(Position center) {
            return Optional.of(SPOT);
        }

        @Override
        public boolean placeChest(Position at) {
            chests.put(at, new LinkedHashMap<>());
            return true;
        }

        @Override
        public Observation observe(Position chest) {
            return chests.containsKey(chest) ? new Present(Map.copyOf(chests.get(chest)), 27) : new Missing();
        }

        @Override
        public void show(Position chest, Map<ResourceId, Long> display) {
            chests.put(chest, new LinkedHashMap<>(display));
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

    private final World world = new World();
    private final StorehouseKeeper keeper = new StorehouseKeeper(new InMemoryVillageRepository(), world);
    private final Village village = Village.found(new VillageId(new UUID(0, 7)),
            VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Corrida", 1L, 0L);

    @Test
    void players_taking_and_putting_never_create_or_lose_goods() {
        village.stockpile().deposit(OAK_LOG, 2);
        village.stockpile().deposit(BREAD, 500);
        village.stockpile().deposit(IRON, 200);
        keeper.keep(village);
        var random = new Random(3);
        long breadInPockets = 0;
        long ironInPockets = 0;
        for (int step = 0; step < 500; step++) {
            var chest = world.chests.get(SPOT);
            var item = random.nextBoolean() ? BREAD : IRON;
            long amount = 1 + random.nextInt(40);
            if (random.nextBoolean()) {
                long taken = Math.min(amount, chest.getOrDefault(item, 0L));
                chest.merge(item, -taken, Long::sum);
                if (chest.get(item) == 0) {
                    chest.remove(item);
                }
                if (item.equals(BREAD)) {
                    breadInPockets += taken;
                } else {
                    ironInPockets += taken;
                }
            } else {
                long put = Math.min(amount, item.equals(BREAD) ? breadInPockets : ironInPockets);
                if (put > 0) {
                    chest.merge(item, put, Long::sum);
                    if (item.equals(BREAD)) {
                        breadInPockets -= put;
                    } else {
                        ironInPockets -= put;
                    }
                }
            }
            if (random.nextInt(3) == 0) {
                keeper.keep(village);
            }
        }
        keeper.keep(village);

        assertThat(village.stockpile().amount(BREAD) + breadInPockets).isEqualTo(500);
        assertThat(village.stockpile().amount(IRON) + ironInPockets).isEqualTo(200);
    }

    @Test
    void the_mirror_stays_consistent_whatever_the_village_and_the_world_do() {
        village.stockpile().deposit(OAK_LOG, 40);
        village.stockpile().deposit(BREAD, 300);
        keeper.keep(village);
        var random = new Random(5);
        for (int step = 0; step < 800; step++) {
            switch (random.nextInt(6)) {
                case 0 -> village.stockpile().deposit(random.nextBoolean() ? BREAD : IRON, 1 + random.nextInt(50));
                case 1 -> village.stockpile().withdrawUpTo(random.nextBoolean() ? BREAD : IRON, 1 + random.nextInt(80));
                case 2 -> world.chests.remove(SPOT);
                case 3 -> {
                    var chest = world.chests.get(SPOT);
                    if (chest != null) {
                        chest.merge(BREAD, (long) random.nextInt(30), Long::sum);
                    }
                }
                case 4 -> {
                    var chest = world.chests.get(SPOT);
                    if (chest != null) {
                        chest.remove(random.nextBoolean() ? BREAD : IRON);
                    }
                }
                default -> keeper.keep(village);
            }
            if (random.nextInt(4) == 0) {
                keeper.keep(village);
                for (var item : new ResourceId[] {BREAD, IRON, OAK_LOG}) {
                    assertThat(village.stockpile().amount(item)).isGreaterThanOrEqualTo(0);
                }
                var chest = world.chests.get(SPOT);
                if (chest != null && village.storehouse().isPresent()) {
                    var shown = village.storehouse().orElseThrow().shown();
                    assertThat(chest).containsExactlyInAnyOrderEntriesOf(shown);
                    shown.forEach((item, amount) ->
                            assertThat(amount).isLessThanOrEqualTo(village.stockpile().amount(item)));
                }
            }
        }
    }
}
