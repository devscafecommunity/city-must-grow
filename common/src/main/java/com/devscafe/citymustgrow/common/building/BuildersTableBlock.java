package com.devscafe.citymustgrow.common.building;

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
 * The builder's table: the workstation of the builder's workshop, where the village's works are
 * kept (decision {@code villagers-oficios-e-governacao}, the builder's office). Used, it opens the
 * book of the village whose land it is on, where its works, what it is building and the tree of
 * what it may build are read.
 */
public final class BuildersTableBlock extends Block {

    public static final MapCodec<BuildersTableBlock> CODEC = simpleCodec(BuildersTableBlock::new);

    public BuildersTableBlock(Properties properties) {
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
            CityMustGrow.running().ifPresent(mod -> mod.onBuildersTableUse(reader, pos));
        }
        return InteractionResult.CONSUME;
    }
}
