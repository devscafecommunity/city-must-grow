package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.defense.LevelLighting;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.GrowthNeeds;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Village progression, step 4: lamps, footpaths, bridges, the wall and more guards are answers of
 * the village's needs. These run against the mod as it runs in the world, where each system asks
 * the needs before it works.
 */
final class WorksGameTests {

    private static final BlockPos CENTER = new BlockPos(12, 1, 12);
    private static final int ROOF = 12;
    private static final ResourceId CONNECTION = ResourceId.parse("citymustgrow:connection");
    private static final ResourceId LIGHT = ResourceId.parse("citymustgrow:light");

    private WorksGameTests() {
    }

    /**
     * A hamlet lays no footpaths (all it has goes to its hall): its house waits, and the need for
     * connection presses with no answer. Once it is a village the same look lays the path.
     */
    static void aVillageLaysItsFootpathsFromItsTownHallOn(GameTestHelper helper) {
        ground(helper);
        var village = found(helper, "Caminhos Teste");
        var corner = helper.absolutePos(new BlockPos(2, 0, 2));
        village.plan().add(new Lot(ResourceId.parse("house"), new Position(corner.getX(), corner.getY(), corner.getZ()), 5, 5));
        helper.setBlock(new BlockPos(4, 1, 6), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(new BlockPos(4, 2, 6), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        var growth = dimension(helper).growth();

        int waiting = growth.unconnected(village);
        int asHamlet = growth.layWays(village);
        var hamlet = need(growth.ranking(village), CONNECTION);
        village.raiseLevel(VillageLevel.VILLAGE);
        var settled = need(growth.ranking(village), CONNECTION);
        int asVillage = growth.layWays(village);
        int left = growth.unconnected(village);
        var after = need(growth.ranking(village), CONNECTION);

        villages(helper).remove(village.id());
        helper.assertTrue(waiting == 1, "the house waits for its footpath: " + waiting);
        helper.assertTrue(asHamlet == 0 && hamlet.pressure() > 0 && hamlet.works().isEmpty(),
                "a hamlet feels the need and lays nothing, laid " + asHamlet + ", pressure " + hamlet.pressure());
        helper.assertTrue(settled.works().contains(VillageWork.PATHS), "a village answers with footpaths: " + settled.works());
        helper.assertTrue(asVillage >= 5 && left == 0, "the village lays the path, laid " + asVillage + ", waiting " + left);
        helper.assertBlockPresent(Blocks.DIRT_PATH, new BlockPos(4, 0, 7));
        helper.assertTrue(after.pressure() == 0, "connected, the need is gone: " + after.pressure());
        helper.succeed();
    }

    /**
     * A dark spot the village knows of presses on its need for light; lamps answer it from a
     * village on, and once the post is lit the need is gone.
     */
    static void aDarkSpotPressesForLightUntilItIsLit(GameTestHelper helper) {
        ground(helper);
        var village = found(helper, "Luz Teste");
        var dimension = dimension(helper);
        var lighting = new LevelLighting(helper.getLevel());

        var post = lighting.markDarkSpot(village, helper.absolutePos(new BlockPos(6, 1, 5)));
        int dark = dimension.defense().darkSpots(village);
        var hamlet = need(dimension.growth().ranking(village), LIGHT);
        village.raiseLevel(VillageLevel.VILLAGE);
        var settled = need(dimension.growth().ranking(village), LIGHT);
        boolean ordered = dimension.growth().ordered(village, VillageWork.LAMPS);
        village.stockpile().deposit(ResourceId.parse("oak_log"), 2);
        village.stockpile().deposit(ResourceId.parse("coal"), 1);
        boolean lit = post.isPresent() && lighting.light(village, lighting.marks(village).getFirst());
        int darkAfter = dimension.defense().darkSpots(village);
        int lamps = dimension.defense().lamps(village);
        var after = need(dimension.growth().ranking(village), LIGHT);

        villages(helper).remove(village.id());
        helper.assertTrue(post.isPresent() && dark == 1, "the post waiting for its light is a dark spot: " + dark);
        helper.assertTrue(hamlet.pressure() > 0 && hamlet.works().isEmpty(), "a hamlet feels the dark and puts up no lamps");
        helper.assertTrue(settled.works().contains(VillageWork.LAMPS) && ordered, "a village answers with lamps: " + settled.works());
        helper.assertTrue(lit && darkAfter == 0 && lamps == 1, "lit: dark " + darkAfter + ", lamps " + lamps);
        helper.assertTrue(after.pressure() == 0, "nothing dark, nothing presses: " + after.pressure());
        helper.succeed();
    }

    /** A villager killed in the village is counted, and the village's need for security feels it. */
    static void aVillageCountsTheVillagersItLoses(GameTestHelper helper) {
        ground(helper);
        var village = found(helper, "Luto Teste");
        var villager = helper.spawn(EntityType.VILLAGER, CENTER.offset(2, 0, 0));
        villager.setNoAi(true);

        // Seen by the watch for a few steps first, then killed.
        helper.runAfterDelay(30, () -> villager.kill(helper.getLevel()));
        helper.succeedWhen(() -> {
            long killed = village.lately(Incidents.Kind.VILLAGERS_KILLED);
            if (killed < 1) {
                throw helper.assertionException(net.minecraft.network.chat.Component.literal(
                        "the village should count the villager it lost, counted " + killed));
            }
            var security = need(dimension(helper).growth().ranking(village), ResourceId.parse("citymustgrow:security"));
            villages(helper).remove(village.id());
            helper.assertTrue(security.pressure() >= 30, "a village of none that lost one feels unsafe: " + security.pressure());
        });
    }

    private static GrowthNeeds.Ranked need(java.util.List<GrowthNeeds.Ranked> ranking, ResourceId need) {
        return ranking.stream().filter(ranked -> ranked.need().id().equals(need)).findFirst().orElseThrow();
    }

    private static DimensionRuntime dimension(GameTestHelper helper) {
        return CityMustGrow.running().orElseThrow().runtime().orElseThrow()
                .dimension(helper.getLevel().dimension()).orElseThrow();
    }

    /** A hamlet at the center, as if it already had its garrison. */
    private static Village found(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), name,
                level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        return village;
    }

    private static void ground(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }
}
