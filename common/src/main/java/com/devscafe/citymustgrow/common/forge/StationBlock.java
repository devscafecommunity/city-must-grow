package com.devscafe.citymustgrow.common.forge;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A station of the forge. Every station is this block: {@code lit} says a fire burns in it,
 * {@code holding} that something lies on or in it (a piece on the forge or the anvil, blooms in the
 * bloomery, water in the tub), so both are seen without a screen. A use with the main hand is
 * handed to {@link Stations#use}, which is where the click mapping lives.
 */
public final class StationBlock extends Block implements EntityBlock {

    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final BooleanProperty HOLDING = BooleanProperty.create("holding");

    public static final MapCodec<StationBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Station.CODEC.fieldOf("station").forGetter(StationBlock::station),
            propertiesCodec()).apply(instance, (station, properties) -> new StationBlock(properties, station)));

    private final Station station;

    public StationBlock(Properties properties, Station station) {
        super(properties);
        this.station = station;
        registerDefaultState(stateDefinition.any().setValue(LIT, false).setValue(HOLDING, false));
    }

    public Station station() {
        return station;
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT, HOLDING);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return station.shape();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return station.holds() ? new StationBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || !station.holds() || type != ForgeContent.entityType()) {
            return null;
        }
        return (world, pos, now, entity) -> Stations.tick((ServerLevel) world, pos, now, (StationBlockEntity) entity);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server && player instanceof ServerPlayer smith) {
            var step = Stations.use(station, server, pos, smith, stack);
            if (step != null && !step.message().isEmpty()) {
                smith.displayClientMessage(step.text(), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** The words of a step, for whoever shows them. */
    public static Component words(Stations.Step step) {
        return step.text();
    }
}
