package com.devscafe.citymustgrow.common.storehouse;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.trade.Goods;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.port.StorehouseWorld;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Village chests in a {@link ServerLevel}: {@link VillageChestBlock}s, built only near a player (the
 * village center is entity-ticking) and only when {@code mob_griefing} is on.
 */
public final class LevelStorehouse implements StorehouseWorld {

    /** Candidate chest spots around the center, nearest ring first, deterministic order. */
    private static final List<BlockPos> SPOT_OFFSETS = List.of(
            new BlockPos(2, 0, 0), new BlockPos(-2, 0, 0), new BlockPos(0, 0, 2), new BlockPos(0, 0, -2),
            new BlockPos(2, 0, 2), new BlockPos(-2, 0, 2), new BlockPos(2, 0, -2), new BlockPos(-2, 0, -2),
            new BlockPos(3, 0, 0), new BlockPos(-3, 0, 0), new BlockPos(0, 0, 3), new BlockPos(0, 0, -3));
    private static final int SPOT_HEIGHT_RANGE = 2;

    private final ServerLevel level;

    public LevelStorehouse(ServerLevel level) {
        this.level = level;
    }

    @Override
    public Optional<Position> findChestSpot(Position center) {
        var centerPos = toBlockPos(center);
        if (!level.isPositionEntityTicking(centerPos)) {
            return Optional.empty();
        }
        return SPOT_OFFSETS.stream()
                .flatMap(offset -> IntStream.rangeClosed(-SPOT_HEIGHT_RANGE, SPOT_HEIGHT_RANGE)
                        .mapToObj(dy -> centerPos.offset(offset).above(dy)))
                .filter(this::canHoldChest)
                .findFirst()
                .map(SettlementScanner::position);
    }

    @Override
    public boolean placeChest(Position at) {
        var pos = toBlockPos(at);
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || !canHoldChest(pos)) {
            return false;
        }
        return level.setBlockAndUpdate(pos, VillageChestBlocks.block().defaultBlockState());
    }

    @Override
    public Observation observe(Position chestPosition) {
        var pos = toBlockPos(chestPosition);
        if (!level.isLoaded(pos)) {
            return Observation.UNLOADED;
        }
        var state = level.getBlockState(pos);
        if (state.is(VillageChestBlocks.block())) {
            return Observation.PRESENT;
        }
        return state.is(Blocks.CHEST) && renew(pos) ? Observation.PRESENT : Observation.MISSING;
    }

    /**
     * A vanilla chest the village kept before it had village chests becomes one where it stands.
     * What it showed was only a copy of the stock and goes with it; what players left in it of
     * their own (stacks with data: named, enchanted, worn) drops out.
     */
    private boolean renew(BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                var stack = chest.removeItemNoUpdate(slot);
                if (!stack.isEmpty() && !stack.getComponentsPatch().isEmpty()) {
                    Block.popResource(level, pos, stack);
                }
            }
        }
        return level.setBlockAndUpdate(pos, VillageChestBlocks.block().defaultBlockState());
    }

    @Override
    public boolean isLog(ResourceId id) {
        return Goods.item(id).map(item -> new ItemStack(item).is(ItemTags.LOGS)).orElse(false);
    }

    private boolean canHoldChest(BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    private static BlockPos toBlockPos(Position position) {
        return new BlockPos(position.x(), position.y(), position.z());
    }
}
