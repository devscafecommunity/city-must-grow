package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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

    public StrategistTableBlock(Properties properties) {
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
        if (level instanceof ServerLevel server) {
            var report = CityMustGrow.running().flatMap(mod -> mod.runtime())
                    .flatMap(runtime -> runtime.dimension(server.dimension()))
                    .flatMap(dimension -> dimension.defense().tableReport(pos))
                    .orElseGet(() -> Component.translatable("citymustgrow.strategist_table.no_village"));
            player.displayClientMessage(report, false);
        }
        return InteractionResult.CONSUME;
    }
}
