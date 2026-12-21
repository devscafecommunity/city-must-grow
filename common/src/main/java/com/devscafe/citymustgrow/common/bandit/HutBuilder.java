package com.devscafe.citymustgrow.common.bandit;

import com.devscafe.citymustgrow.core.bandit.HutPlan;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Lays a hideout's {@link HutPlan} in the world (decision bandidos-e-desvantagem §4): each part as
 * its wood's block, the ground under it made whole, the room inside cleared, and the loot in its
 * chest.
 */
public final class HutBuilder {

    /** The loot in a hideout's chest. */
    static final int LOOT_EMERALDS = 12;
    private static final int CLEAR_ABOVE = 3;

    private record Woods(Block log, Block planks, Block slab) {
    }

    private static final Map<HutPlan.Wood, Woods> WOODS = Map.of(
            HutPlan.Wood.OAK, new Woods(Blocks.OAK_LOG, Blocks.OAK_PLANKS, Blocks.OAK_SLAB),
            HutPlan.Wood.SPRUCE, new Woods(Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB),
            HutPlan.Wood.DARK_OAK, new Woods(Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_SLAB),
            HutPlan.Wood.ACACIA, new Woods(Blocks.ACACIA_LOG, Blocks.ACACIA_PLANKS, Blocks.ACACIA_SLAB),
            HutPlan.Wood.JUNGLE, new Woods(Blocks.JUNGLE_LOG, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_SLAB),
            HutPlan.Wood.BIRCH, new Woods(Blocks.BIRCH_LOG, Blocks.BIRCH_PLANKS, Blocks.BIRCH_SLAB));

    private HutBuilder() {
    }

    /** Lays {@code plan} with its north-west corner at floor level at {@code origin}. How many blocks it laid. */
    public static int build(ServerLevel level, BlockPos origin, HutPlan plan) {
        var woods = WOODS.get(plan.wood());
        // Clear the ground round it (the campfire's yard too) and make it whole beneath.
        for (int x = -1; x <= plan.width(); x++) {
            for (int z = -1; z <= plan.depth() + 2; z++) {
                var column = origin.offset(x, 0, z);
                for (int y = 1; y <= HutPlan.WALL_HEIGHT + 1 + CLEAR_ABOVE; y++) {
                    level.setBlock(column.above(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                if (level.getBlockState(column).getCollisionShape(level, column).isEmpty()) {
                    level.setBlock(column, Blocks.COARSE_DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        int laid = 0;
        for (var block : plan.blocks()) {
            var pos = origin.offset(block.x(), block.y(), block.z());
            level.setBlock(pos, state(block.part(), woods), Block.UPDATE_CLIENTS);
            laid++;
        }
        var chest = origin.offset(1, 1, 1);
        if (level.getBlockEntity(chest) instanceof ChestBlockEntity box) {
            box.setItem(0, new ItemStack(Items.EMERALD, LOOT_EMERALDS));
            box.setItem(1, new ItemStack(Items.BREAD, 4));
        }
        return laid;
    }

    private static BlockState state(HutPlan.Part part, Woods woods) {
        return switch (part) {
            case FLOOR -> woods.planks().defaultBlockState();
            case LOG -> woods.log().defaultBlockState();
            case PLANK -> woods.planks().defaultBlockState();
            case ROOF -> woods.slab().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
            case AIR -> Blocks.AIR.defaultBlockState();
            case CHEST -> Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);
            case STRAW -> Blocks.HAY_BLOCK.defaultBlockState();
            case CAMPFIRE -> Blocks.CAMPFIRE.defaultBlockState();
        };
    }

    /** Whether the block at {@code pos} is the plan's log: the hut stands there. */
    static boolean standsAt(ServerLevel level, BlockPos origin, HutPlan plan) {
        return level.getBlockState(origin.offset(0, 1, 0)).is(WOODS.get(plan.wood()).log());
    }
}
