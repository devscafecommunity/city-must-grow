package com.devscafe.citymustgrow.common.info;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The village board, in the square or the hall: where a village is read (its book) and, while it
 * has no merchant of its own, where it trades (its market). Villagers do not trade on their own
 * (decision villagers-oficios-e-governacao §5 and §6).
 */
public final class VillageBoardBlock extends Block {

    public static final MapCodec<VillageBoardBlock> CODEC = simpleCodec(VillageBoardBlock::new);

    public VillageBoardBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer reader) {
            CityMustGrow.running().ifPresent(mod -> mod.onBoardUse(reader, pos));
        }
        return InteractionResult.CONSUME;
    }
}
