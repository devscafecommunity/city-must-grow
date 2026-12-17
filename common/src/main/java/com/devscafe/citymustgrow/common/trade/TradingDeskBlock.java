package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The trading desk: the merchant's job site, in the village's market, and where its market is
 * opened (decision villagers-oficios-e-governacao §5). A counter with the merchant's scale and
 * coins on it.
 */
public final class TradingDeskBlock extends Block {

    public static final MapCodec<TradingDeskBlock> CODEC = simpleCodec(TradingDeskBlock::new);
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);

    public TradingDeskBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer trader) {
            CityMustGrow.running().ifPresent(mod -> mod.onDeskUse(trader, pos));
        }
        return InteractionResult.CONSUME;
    }
}
