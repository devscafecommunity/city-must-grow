package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain.Surface;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.VillagePlan;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The lot planner on real terrain: it reads the ground through {@link LevelTerrain} and puts a
 * lot only on natural, dry, flat ground (not on water, a player's platform or a tree).
 */
final class PlanningGameTests {

    private static final BlockPos CENTER = new BlockPos(12, 1, 12);
    private static final BlockPos TREE = new BlockPos(16, 1, 15);
    /** Small radius so every candidate stays inside the 24x24 plan_area structure. */
    private static final LotPlanner.Settings SETTINGS = new LotPlanner.Settings(9, 3, 1, 2, 1);
    private static final int LOT_SIZE = 5;
    /** The barrier roof sits right above the 6-high plan_area structure. */
    private static final int ROOF = 6;

    private PlanningGameTests() {
    }

    static void lotsGoOnFreeNaturalGround(GameTestHelper helper) {
        // The test box is roofed with barriers, which the heightmap rightly sees as "built over".
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        floor(helper, 0, 23, 0, 23, Blocks.GRASS_BLOCK);
        floor(helper, 0, 11, 0, 23, Blocks.WATER);        // a lake on the west half
        floor(helper, 12, 23, 0, 9, Blocks.OAK_PLANKS);    // a player's platform in the north-east
        IntStream.rangeClosed(1, 3).forEach(dy -> helper.setBlock(TREE.atY(dy), Blocks.OAK_LOG));

        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var lot = new LotPlanner(SETTINGS)
                .plan(ResourceId.of("citymustgrow", "test"), LOT_SIZE, LOT_SIZE, center, new VillagePlan(),
                        new LevelTerrain(helper.getLevel()))
                .orElseThrow(() -> helper.assertionException(Component.literal("the south-east is free: a lot must fit")));

        helper.assertTrue(lot.origin().y() == helper.absolutePos(BlockPos.ZERO).getY(),
                "the lot should be levelled on the grass, at y " + lot.origin().y());
        // Absolute positions: GameTestHelper#relativePos mirrors positions in unrotated tests.
        columns(lot).forEach(column -> helper.assertTrue(helper.getLevel().getBlockState(column).is(Blocks.GRASS_BLOCK),
                "lot column " + column.toShortString() + " should be grass"));
        helper.assertFalse(columns(lot).anyMatch(column -> column.getX() == helper.absolutePos(TREE).getX()
                && column.getZ() == helper.absolutePos(TREE).getZ()), "a tree is not free ground");
        helper.succeed();
    }

    /** Each kind of ground, one column each, as the planner sees it through {@link LevelTerrain}. */
    static void terrainTellsNaturalGroundFromBuiltOrWet(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        var expectations = Map.of(
                Blocks.GRASS_BLOCK, Surface.BUILDABLE, Blocks.SAND, Surface.BUILDABLE, Blocks.STONE, Surface.BUILDABLE,
                Blocks.WATER, Surface.WATER, Blocks.LAVA, Surface.LAVA, Blocks.OAK_PLANKS, Surface.BLOCKED,
                Blocks.OAK_LOG, Surface.BLOCKED, Blocks.DIRT_PATH, Surface.WAY, Blocks.COBBLESTONE, Surface.BLOCKED,
                Blocks.STONE_SLAB, Surface.BUILDABLE);
        var terrain = new LevelTerrain(helper.getLevel());
        var x = new int[] {2};
        expectations.forEach((block, expected) -> {
            var column = new BlockPos(x[0], 0, 2);
            x[0] += 2;
            helper.setBlock(column, block);
            var absolute = helper.absolutePos(column);
            var read = terrain.column(absolute.getX(), absolute.getZ());
            helper.assertTrue(read.surface() == expected && read.groundY() == absolute.getY(),
                    block.getName().getString() + " should read as " + expected + " at " + absolute.getY() + ", got " + read);
        });
        helper.succeed();
    }

    private static void floor(GameTestHelper helper, int x0, int x1, int z0, int z1, Block block) {
        BlockPos.betweenClosed(new BlockPos(x0, 0, z0), new BlockPos(x1, 0, z1))
                .forEach(pos -> helper.setBlock(pos.immutable(), block));
    }

    private static Stream<BlockPos> columns(Lot lot) {
        return IntStream.rangeClosed(lot.origin().x(), lot.maxX()).boxed()
                .flatMap(x -> IntStream.rangeClosed(lot.origin().z(), lot.maxZ())
                        .mapToObj(z -> new BlockPos(x, lot.origin().y(), z)));
    }
}
