package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.common.config.ServerConfig;
import com.devscafe.citymustgrow.common.info.VillageInfo;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.VillageProgress;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Decline;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** Decision {@code historia-das-vilas.md} §4: villages decline as well as grow. */
final class DeclineGameTests {

    private static final BlockPos CENTER = new BlockPos(12, 1, 12);
    /** Everything a town needs, on lots far from the test: only the books are read, nothing is built. */
    private static final List<ResourceId> A_TOWNS_BUILDINGS = List.of(VillageLevel.TOWN_HALL,
            ResourceId.parse("citymustgrow:storehouse"), ResourceId.parse("citymustgrow:farm"),
            ResourceId.parse("citymustgrow:farm"), ResourceId.parse("citymustgrow:builders_workshop"));

    private DeclineGameTests() {
    }

    /**
     * A town that loses its people is seen short of its level day after day; after the days the
     * server config gives it falls back to a village, keeps the town as its peak, writes it in its
     * chronicle, and its book says how it fares and what it once was. With decline off in the
     * config, the same town keeps its level however long it lacks.
     */
    static void aTownShortOfItsPeopleFallsBackAndItsBookSaysItWasOnceATown(GameTestHelper helper) {
        var dimension = dimension(helper);
        var growth = dimension.growth();
        var file = CityMustGrow.running().orElseThrow().configFile();
        var kept = file.config();
        int fallAfter = kept.decline().levelFallAfterDays();
        var village = foundATown(helper, growth);
        var problems = new ArrayList<String>();
        try {
            village.shrinkPopulation(village.population() - 2);

            live(village, growth, fallAfter - 1);
            if (village.level() != VillageLevel.TOWN) {
                problems.add("a day short of the deadline it is still a town, got level " + village.level());
            }
            live(village, growth, 1);
            if (village.level() != VillageLevel.VILLAGE || village.peakLevel() != VillageLevel.TOWN) {
                problems.add("on the deadline it falls to a village and keeps the town as its peak, got level "
                        + village.level() + ", peak " + village.peakLevel());
            }
            var last = village.life().chronicle().entries().getLast();
            if (!last.equals(new Chronicle.Entry(village.day(), VillageProgress.LEVEL_DOWN, VillageLevel.VILLAGE))) {
                problems.add("its chronicle says it fell to a village, got " + last);
            }
            var book = VillageInfo.book(dimension, village, helper.getLevel().getGameTime());
            if (!book.fortune().known() || !book.fallen() || book.fortune().peak() != VillageLevel.TOWN) {
                problems.add("its book says how it fares and that it was once a town, got " + book.fortune());
            }

            file.use(withDecline(kept, Decline.OFF));
            village.setLevel(VillageLevel.TOWN);
            live(village, growth, 3 * fallAfter);
            if (village.level() != VillageLevel.TOWN) {
                problems.add("with decline off a town keeps its level, got " + village.level());
            }
        } finally {
            file.use(kept);
            villages(helper).remove(village.id());
        }
        helper.assertTrue(problems.isEmpty(), problems.toString());
        helper.succeed();
    }

    /** A town as its books say: its buildings stand, ten people live in it and it has bread. */
    private static Village foundATown(GameTestHelper helper, LevelGrowth growth) {
        var level = helper.getLevel();
        var name = "Queda Teste";
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), name,
                level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        GameTestSupport.garrisoned(helper, village);
        for (int i = 0; i < A_TOWNS_BUILDINGS.size(); i++) {
            village.plan().add(new Lot(A_TOWNS_BUILDINGS.get(i), new Position(20_000 + 100 * i, 1, 20_000), 1, 1));
        }
        village.growPopulation(10);
        village.stockpile().deposit(ResourceId.parse("bread"), 400);
        growth.advance(village);
        if (village.level() != VillageLevel.TOWN) {
            villages(helper).remove(village.id());
            throw helper.assertionException(net.minecraft.network.chat.Component.literal(
                    "the town's books should make it a town, got level " + village.level()));
        }
        return village;
    }

    /** The village lives {@code days} more days, looked at once each. */
    private static void live(Village village, LevelGrowth growth, int days) {
        for (int day = 0; day < days; day++) {
            village.markSimulatedUntil(village.simulatedUntil() + GameTime.TICKS_PER_DAY);
            growth.advance(village);
        }
    }

    private static ServerConfig withDecline(ServerConfig config, Decline decline) {
        return new ServerConfig(config.switches(), config.detection(), config.maxConcurrentWorks(), config.lifecycle(),
                config.mergeWithinBlocks(), config.colonization(), config.cartographerRequired(), config.vanillaTrading(),
                decline);
    }

    private static DimensionRuntime dimension(GameTestHelper helper) {
        return CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(helper.getLevel().dimension()).orElseThrow();
    }
}
