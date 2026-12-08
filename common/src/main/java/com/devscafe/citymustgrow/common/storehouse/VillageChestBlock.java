package com.devscafe.citymustgrow.common.storehouse;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import com.devscafe.citymustgrow.protocol.VillageChestMenu;

/**
 * The village chest: the block that opens onto a village's stock, by pages (playtest: the vanilla
 * chest was always full). It holds nothing itself. The one a village built opens its own stock; one
 * placed by hand opens the stock of the village it stands in.
 */
public final class VillageChestBlock extends Block {

    public static final MapCodec<VillageChestBlock> CODEC = simpleCodec(VillageChestBlock::new);

    public VillageChestBlock(Properties properties) {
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
        if (level instanceof ServerLevel server && player instanceof ServerPlayer opener) {
            VillageChestView.open(server, pos, opener).ifPresentOrElse(
                    view -> opener.openMenu(new SimpleMenuProvider(
                            (id, inventory, user) -> new VillageChestMenu(id, inventory, view, view.data(), view),
                            Component.translatable("citymustgrow.village_chest.title", view.villageName()))),
                    () -> opener.displayClientMessage(Component.translatable("citymustgrow.village_chest.no_village"), true));
        }
        return InteractionResult.CONSUME;
    }
}
