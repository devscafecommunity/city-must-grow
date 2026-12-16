package com.devscafe.citymustgrow.common.contract;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The contract block: a barrel (same hardness) with the contract pinned on its sides, and a {@link ContractEntity}. Use it to open
 * it; sneak-use with an empty hand switches it between buying and selling.
 */
public final class ContractBlock extends BaseEntityBlock {

    public static final MapCodec<ContractBlock> CODEC = simpleCodec(ContractBlock::new);

    public ContractBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ContractEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, ContractBlocks.entityType(), ContractEntity::tick);
    }

    /** Placed by a player: theirs, registered at once; over a limit, it is refused and the item given back. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)
                || !(level.getBlockEntity(pos) instanceof ContractEntity contract)) {
            return;
        }
        if (placer instanceof ServerPlayer player) {
            contract.ownedBy(player.getUUID());
        }
        var hub = ContractHub.current();
        if (hub.isEmpty()) {
            return;
        }
        if (contract.claim(server, hub.get())) {
            if (contract.lastClaim() == com.devscafe.citymustgrow.core.contract.ContractBook.Claim.RECOVERED
                    && placer instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable("citymustgrow.contract.recovered",
                        contract.level(server)), true);
            }
            return;
        }
        level.removeBlock(pos, false);
        if (placer instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("citymustgrow.contract.refused." + contract.lastClaim().name()
                    .toLowerCase(java.util.Locale.ROOT)), true);
            if (!player.hasInfiniteMaterials()) {
                player.getInventory().placeItemBackInInventory(stack.copyWithCount(1));
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof ContractEntity contract) {
            if (player.isShiftKeyDown()) {
                var mode = contract.cycleMode();
                player.displayClientMessage(Component.translatable("citymustgrow.contract.mode." + mode.name().toLowerCase(java.util.Locale.ROOT)), true);
            } else {
                player.openMenu(contract);
            }
        }
        return InteractionResult.CONSUME;
    }
}
