package com.devscafe.citymustgrow.common.defense;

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
 * The strategist's table: where a village enlists its guards. With one in its land a village may
 * field guards past its founding garrison, up to what its level and its people allow
 * ({@link com.devscafe.citymustgrow.core.defense.GuardRecruitment#cap}). Used, it tells how many
 * guards the village has and may have.
 */
public final class StrategistTableBlock extends Block {

    public static final MapCodec<StrategistTableBlock> CODEC = simpleCodec(StrategistTableBlock::new);

    /** A table: its top and the legs under it. */
    private static final net.minecraft.world.phys.shapes.VoxelShape SHAPE = Block.box(0, 0, 0, 16, 15, 16);

    public StrategistTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                                                                   BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        return SHAPE;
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
            CityMustGrow.running().ifPresent(mod -> mod.onStrategistTableUse(reader, pos));
        }
        return InteractionResult.CONSUME;
    }
}
