package com.devscafe.citymustgrow.common.work;

import static com.devscafe.citymustgrow.common.work.WorldScan.itemId;
import static com.devscafe.citymustgrow.common.work.WorldScan.toBlockPos;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.work.Underground;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The ground of a {@link ServerLevel} as the village's mine ({@link com.devscafe.citymustgrow.core.work.Mining})
 * sees it: stone, ores and soil are dug; water, lava, sand or gravel that would fall, bedrock and
 * anything built end the mine. Mines start on natural ground outside the village's lots and are lit
 * with torches. Respects {@code mob_griefing}.
 */
public final class LevelUnderground implements Underground {

    private static final List<TagKey<Block>> MINABLE = List.of(BlockTags.BASE_STONE_OVERWORLD, BlockTags.DIRT,
            BlockTags.COAL_ORES, BlockTags.IRON_ORES, BlockTags.COPPER_ORES, BlockTags.GOLD_ORES,
            BlockTags.REDSTONE_ORES, BlockTags.LAPIS_ORES, BlockTags.DIAMOND_ORES, BlockTags.EMERALD_ORES);
    /** Torches go where the block light is below this: a lit mine is not lit twice. */
    private static final int LIT = 8;
    /** Mines start this far from any lot. */
    private static final int LOT_MARGIN = 3;

    private final ServerLevel level;
    private final Supplier<List<Lot>> lots;

    public LevelUnderground(ServerLevel level, Supplier<List<Lot>> lots) {
        this.level = level;
        this.lots = lots;
    }

    @Override
    public Kind kind(Position block) {
        var pos = toBlockPos(block);
        if (!level.isLoaded(pos)) {
            return Kind.BLOCKED;
        }
        var state = level.getBlockState(pos);
        if (!state.getFluidState().isEmpty()) {
            return Kind.BLOCKED;
        }
        if (state.isAir() || state.canBeReplaced()) {
            return Kind.OPEN;
        }
        if (state.getBlock() instanceof FallingBlock || state.getDestroySpeed(level, pos) < 0) {
            return Kind.BLOCKED;
        }
        return isMinable(state) ? Kind.MINABLE : Kind.BLOCKED;
    }

    @Override
    public boolean dangerBeside(Position block, Set<Position> mine) {
        var pos = toBlockPos(block);
        for (var direction : Direction.values()) {
            var beside = pos.relative(direction);
            if (!level.isLoaded(beside)) {
                return true;
            }
            var state = level.getBlockState(beside);
            if (!state.getFluidState().isEmpty()
                    || direction == Direction.UP && state.getBlock() instanceof FallingBlock) {
                return true;
            }
            boolean cave = state.isAir() && !level.canSeeSky(beside) && !mine.contains(SettlementScanner.position(beside));
            if (cave) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Map<ResourceId, Integer> dig(Position block) {
        var pos = toBlockPos(block);
        var state = level.getBlockState(pos);
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || !isMinable(state)) {
            return Map.of();
        }
        var drops = new TreeMap<ResourceId, Integer>();
        Block.getDrops(state, level, pos, null).forEach(stack -> drops.merge(itemId(stack.getItem()), stack.getCount(), Integer::sum));
        level.destroyBlock(pos, false);
        return drops;
    }

    @Override
    public void light(Position feet) {
        var pos = toBlockPos(feet);
        if (level.getGameRules().get(GameRules.MOB_GRIEFING) && level.getBlockState(pos).isAir()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && level.getBrightness(LightLayer.BLOCK, pos) < LIT) {
            level.setBlockAndUpdate(pos, Blocks.TORCH.defaultBlockState());
        }
    }

    @Override
    public Optional<Position> entrance(Position center, int minDistance, int radius) {
        long min = (long) minDistance * minDistance;
        var village = lots.get();
        return WorldScan.columnsByDistance(level, toBlockPos(center), radius)
                .filter(column -> {
                    long dx = column.getX() - center.x();
                    long dz = column.getZ() - center.z();
                    return dx * dx + dz * dz >= min;
                })
                .filter(column -> village.stream().noneMatch(lot -> lot.distanceSquaredTo(SettlementScanner.position(column))
                        < (long) LOT_MARGIN * LOT_MARGIN))
                .map(column -> level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column))
                .filter(this::standsOnNaturalGround)
                .map(SettlementScanner::position)
                .findFirst();
    }

    private boolean standsOnNaturalGround(BlockPos feet) {
        var ground = feet.below();
        BlockState below = level.getBlockState(ground);
        return below.getFluidState().isEmpty() && !below.is(Blocks.DIRT_PATH)
                && (below.is(BlockTags.DIRT) || below.is(BlockTags.BASE_STONE_OVERWORLD))
                && level.getBlockState(feet).canBeReplaced() && level.getBlockState(feet).getFluidState().isEmpty()
                && level.getBlockState(feet.above()).canBeReplaced();
    }

    private static boolean isMinable(BlockState state) {
        return MINABLE.stream().anyMatch(state::is);
    }
}
