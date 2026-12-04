package com.devscafe.citymustgrow.common.work;

import static com.devscafe.citymustgrow.common.work.WorldScan.itemId;
import static com.devscafe.citymustgrow.common.work.WorldScan.toBlockPos;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.work.Rock;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Quarryable rock of a {@link ServerLevel}. A block qualifies when it is natural rock (base stone
 * or coal/iron/copper ore), sits in an exposed face a villager can stand next to (feet level up
 * to two blocks below it), and whatever is on top of it is natural too, so nothing built is ever
 * undermined. The ground is never lowered: floors and steps (uncovered rock at feet level) are
 * not taken, so mining cuts into cliffs and hills but never digs pits or flattens the land.
 * Respects {@code mob_griefing}.
 */
public final class LevelRock implements Rock {

    private static final List<TagKey<Block>> ROCK = List.of(
            BlockTags.BASE_STONE_OVERWORLD, BlockTags.COAL_ORES, BlockTags.IRON_ORES, BlockTags.COPPER_ORES);
    /** Rock is looked for from a little below the village center to a few blocks above it. */
    private static final int BELOW = 4;
    private static final int ABOVE = 6;
    private static final int MAX_STEP_DOWN = 2;

    private final ServerLevel level;

    public LevelRock(ServerLevel level) {
        this.level = level;
    }

    @Override
    public Stream<Position> minableRockNear(Position around, int radius) {
        var center = toBlockPos(around);
        return WorldScan.columnsByDistance(level, center, radius)
                .flatMap(column -> IntStream.rangeClosed(-BELOW, ABOVE)
                        .mapToObj(dy -> new BlockPos(column.getX(), center.getY() + dy, column.getZ())))
                .filter(this::isMinable)
                .map(SettlementScanner::position);
    }

    @Override
    public Map<ResourceId, Integer> mine(Position block) {
        var pos = toBlockPos(block);
        if (!isMinable(pos) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return Map.of();
        }
        var drops = new TreeMap<ResourceId, Integer>();
        Block.getDrops(level.getBlockState(pos), level, pos, null)
                .forEach(stack -> drops.merge(itemId(stack.getItem()), stack.getCount(), Integer::sum));
        level.destroyBlock(pos, false);
        return drops;
    }

    private boolean isMinable(BlockPos pos) {
        var above = level.getBlockState(pos.above());
        if (!isRock(level.getBlockState(pos)) || !isNatural(above)) {
            return false;
        }
        // An uncovered block at someone's feet level is ground (a step): mining it would lower the
        // land. Uncovered rock is only taken when it is above the feet of whoever mines it.
        int lowestRise = above.isAir() ? 1 : 0;
        return hasStandingSpotBeside(pos, lowestRise);
    }

    private static boolean isRock(BlockState state) {
        return ROCK.stream().anyMatch(state::is);
    }

    /** Air, rock or soil: nothing a player or village built. */
    private static boolean isNatural(BlockState state) {
        return state.isAir() || isRock(state) || state.is(BlockTags.DIRT);
    }

    /** A spot beside {@code pos} where feet are {@code lowestRise}..2 blocks below it. */
    private boolean hasStandingSpotBeside(BlockPos pos, int lowestRise) {
        return Direction.Plane.HORIZONTAL.stream()
                .map(pos::relative)
                .flatMap(beside -> IntStream.rangeClosed(lowestRise, MAX_STEP_DOWN).mapToObj(beside::below))
                .anyMatch(this::canStandAt);
    }

    private boolean canStandAt(BlockPos feet) {
        return level.isLoaded(feet) && level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir()
                && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP);
    }
}
