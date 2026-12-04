package com.devscafe.citymustgrow.common.work;

import static com.devscafe.citymustgrow.common.work.WorldScan.itemId;
import static com.devscafe.citymustgrow.common.work.WorldScan.toBlockPos;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.work.Fields;
import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * The crop fields of a {@link ServerLevel}: any vanilla or modded {@link CropBlock} at full age
 * on farmland. Harvesting uses the block's own loot table and replants the crop at age 0, which
 * uses up one seed: for wheat and beetroot the seeds stay in the field, for carrots and potatoes
 * one of the harvested items is planted again. Respects {@code mob_griefing}.
 */
public final class LevelFields implements Fields {

    private final ServerLevel level;

    public LevelFields(ServerLevel level) {
        this.level = level;
    }

    @Override
    public Stream<Position> ripeCropsNear(Position around, int radius) {
        var center = toBlockPos(around);
        return WorldScan.columnsAround(level, center, radius)
                .flatMap(column -> WorldScan.lowestInColumn(column, this::isRipeCrop).stream())
                .sorted(Comparator.comparingDouble((BlockPos crop) -> crop.distSqr(center))
                        .thenComparing(BlockPos::getX).thenComparing(BlockPos::getZ))
                .map(SettlementScanner::position);
    }

    @Override
    public Map<ResourceId, Integer> harvest(Position crop) {
        var pos = toBlockPos(crop);
        if (!isRipeCrop(pos) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return Map.of();
        }
        var state = level.getBlockState(pos);
        var produce = new TreeMap<ResourceId, Integer>();
        Block.getDrops(state, level, pos, null)
                .forEach(stack -> produce.merge(itemId(stack.getItem()), stack.getCount(), Integer::sum));
        level.setBlockAndUpdate(pos, ((CropBlock) state.getBlock()).getStateForAge(0));
        keepSeedInField(produce, itemId(state.getBlock()));
        return produce;
    }

    /** The seed replanted is taken from the harvest; seeds that are not food stay in the field. */
    private static void keepSeedInField(Map<ResourceId, Integer> produce, ResourceId seed) {
        boolean seedIsTheCrop = produce.size() == 1 && produce.containsKey(seed);
        if (seedIsTheCrop) {
            produce.computeIfPresent(seed, (item, count) -> count > 1 ? count - 1 : null);
        } else {
            produce.remove(seed);
        }
    }

    private boolean isRipeCrop(BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)
                && level.getBlockState(pos.below()).is(Blocks.FARMLAND);
    }
}
