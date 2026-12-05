package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.work.LevelUnderground;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.work.Underground.Kind;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

/**
 * The mine's view of the ground: stone and ore are dug (stone as cobblestone), water, falling
 * gravel and built blocks end it, it never opens onto water, it starts on natural ground outside
 * the lots and lights its dark floor with a torch.
 */
final class MineGameTests {

    /** The barrier roof right above the 6-high work_area structure (it hides the sky). */
    private static final int ROOF = 6;

    private MineGameTests() {
    }

    static void theMineDigsStoneStopsAtDangerAndLightsTheDark(GameTestHelper helper) {
        var level = helper.getLevel();
        var lot = SettlementScanner.position(helper.absolutePos(new BlockPos(0, 1, 0)));
        var ground = new LevelUnderground(level, () -> List.of(new Lot(ResourceId.parse("house"), lot, 4, 4)));
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(15, ROOF, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var stone = new BlockPos(10, 1, 4);
        var ore = new BlockPos(10, 1, 6);
        var nearWater = new BlockPos(12, 1, 4);
        helper.setBlock(stone, Blocks.STONE);
        helper.setBlock(ore, Blocks.COAL_ORE);
        helper.setBlock(nearWater, Blocks.STONE);
        helper.setBlock(nearWater.east(), Blocks.WATER);
        helper.setBlock(new BlockPos(2, 1, 6), Blocks.DIAMOND_ORE);
        helper.setBlock(new BlockPos(3, 1, 6), Blocks.GOLD_ORE);
        helper.setBlock(new BlockPos(4, 1, 6), Blocks.IRON_ORE);
        helper.setBlock(new BlockPos(8, 1, 8), Blocks.GRAVEL);
        helper.setBlock(new BlockPos(6, 1, 8), Blocks.OAK_PLANKS);

        helper.assertTrue(ground.kind(position(helper, stone)) == Kind.MINABLE, "stone is dug");
        helper.assertTrue(ground.kind(position(helper, ore)) == Kind.MINABLE, "ore is dug");
        helper.assertTrue(ground.kind(position(helper, new BlockPos(4, 1, 6))) == Kind.MINABLE, "iron feeds the village");
        helper.assertTrue(ground.kind(position(helper, new BlockPos(2, 1, 6))) == Kind.BLOCKED, "diamond is left for players");
        helper.assertTrue(ground.kind(position(helper, new BlockPos(3, 1, 6))) == Kind.BLOCKED, "gold is left for players");
        helper.assertTrue(ground.dig(position(helper, new BlockPos(2, 1, 6))).isEmpty(), "diamond is never dug");
        helper.assertBlockPresent(Blocks.DIAMOND_ORE, new BlockPos(2, 1, 6));
        helper.assertTrue(ground.kind(position(helper, new BlockPos(8, 1, 8))) == Kind.BLOCKED, "gravel would fall");
        helper.assertTrue(ground.kind(position(helper, new BlockPos(6, 1, 8))) == Kind.BLOCKED, "planks are built");
        helper.assertTrue(ground.kind(position(helper, nearWater.east())) == Kind.BLOCKED, "water ends the mine");
        helper.assertTrue(ground.kind(position(helper, new BlockPos(3, 2, 3))) == Kind.OPEN, "air has nothing to dig");
        helper.assertTrue(ground.dangerBeside(position(helper, nearWater), Set.of()), "never open the mine onto water");
        helper.assertTrue(!ground.dangerBeside(position(helper, stone), Set.of()), "open sky is no cave");

        var stoneYield = ground.dig(position(helper, stone));
        helper.assertTrue(stoneYield.equals(Map.of(ResourceId.parse("cobblestone"), 1)), "stone yields cobblestone: " + stoneYield);
        helper.assertBlockPresent(Blocks.AIR, stone);
        helper.assertTrue(ground.dig(position(helper, new BlockPos(6, 1, 8))).isEmpty(), "built blocks are never dug");
        helper.assertBlockPresent(Blocks.OAK_PLANKS, new BlockPos(6, 1, 8));

        var center = position(helper, new BlockPos(8, 1, 5));
        var entrance = ground.entrance(center, 4, 5).orElseThrow();
        long distance = entrance.horizontalDistanceSquared(center);
        helper.assertTrue(entrance.y() == center.y() && distance >= 16 && distance <= 25
                        && new Lot(ResourceId.parse("house"), lot, 4, 4).distanceSquaredTo(entrance) >= 9,
                "a mine starts on the ground, clear of the lot: " + entrance + " for center " + center);

        // A dark floor gets a torch (a roofed pit under stone).
        var pit = new BlockPos(14, 1, 1);
        helper.setBlock(pit.above(), Blocks.STONE);
        helper.setBlock(pit.above().east(), Blocks.STONE);
        ground.light(position(helper, pit));
        helper.assertBlockPresent(Blocks.TORCH, pit);
        helper.succeed();
    }

    private static Position position(GameTestHelper helper, BlockPos relative) {
        return SettlementScanner.position(helper.absolutePos(relative));
    }
}
