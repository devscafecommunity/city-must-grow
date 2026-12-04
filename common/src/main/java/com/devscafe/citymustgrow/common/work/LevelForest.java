package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.work.Forest;
import com.devscafe.citymustgrow.core.work.Tree;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * The trees of a {@link ServerLevel}. Only <em>natural</em> trees qualify: a trunk standing on
 * soil whose logs touch leaves that are not player-placed ({@code persistent=false}). Logs in
 * houses, fences or player builds are therefore never cut. Only loaded chunks are looked at, and breaking
 * respects the {@code mob_griefing} game rule like other villager block changes.
 */
public final class LevelForest implements Forest {

    private static final int MAX_LOGS = 64;
    private static final int MAX_TRUNK_SPREAD = 4;
    private static final int SEARCH_BELOW = 12;
    private static final int SEARCH_ABOVE = 20;

    /** Wood to sapling. Woods without a plantable sapling (mangrove, modded) are not replanted. */
    private static final Map<ResourceId, Block> SAPLINGS = Map.of(
            wood("oak_log"), Blocks.OAK_SAPLING,
            wood("birch_log"), Blocks.BIRCH_SAPLING,
            wood("spruce_log"), Blocks.SPRUCE_SAPLING,
            wood("jungle_log"), Blocks.JUNGLE_SAPLING,
            wood("acacia_log"), Blocks.ACACIA_SAPLING,
            wood("dark_oak_log"), Blocks.DARK_OAK_SAPLING,
            wood("cherry_log"), Blocks.CHERRY_SAPLING,
            wood("pale_oak_log"), Blocks.PALE_OAK_SAPLING);

    private final ServerLevel level;

    public LevelForest(ServerLevel level) {
        this.level = level;
    }

    @Override
    public Optional<Tree> findTree(Position around, int radius) {
        var center = toBlockPos(around);
        return IntStream.rangeClosed(-radius, radius).boxed()
                .flatMap(dx -> IntStream.rangeClosed(-radius, radius).mapToObj(dz -> center.offset(dx, 0, dz)))
                .filter(column -> column.distSqr(center) <= (double) radius * radius)
                .filter(level::isLoaded)
                .map(this::trunkBase)
                .flatMap(Optional::stream)
                .sorted(Comparator.comparingDouble(base -> base.distSqr(center)))
                .map(this::naturalTree)
                .flatMap(Optional::stream)
                .findFirst();
    }

    @Override
    public Optional<ResourceId> fell(Position log) {
        var pos = toBlockPos(log);
        BlockState state = level.getBlockState(pos);
        if (!state.is(BlockTags.LOGS) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return Optional.empty();
        }
        level.destroyBlock(pos, false);
        return Optional.of(itemId(state));
    }

    @Override
    public void replant(Tree tree) {
        var base = toBlockPos(tree.base());
        var sapling = SAPLINGS.get(tree.wood());
        boolean canPlant = sapling != null && level.getBlockState(base).isAir()
                && level.getBlockState(base.below()).is(BlockTags.DIRT);
        if (canPlant) {
            level.setBlockAndUpdate(base, sapling.defaultBlockState());
        }
    }

    // ---- tree recognition ----------------------------------------------------------------------

    /**
     * The lowest log of a trunk in this column: a log standing on soil, within the village's
     * height band. Scanning (not the heightmap) also finds trees under overhangs and roofs.
     */
    private Optional<BlockPos> trunkBase(BlockPos column) {
        return IntStream.rangeClosed(-SEARCH_BELOW, SEARCH_ABOVE)
                .mapToObj(column::above)
                .filter(pos -> level.getBlockState(pos).is(BlockTags.LOGS)
                        && level.getBlockState(pos.below()).is(BlockTags.DIRT))
                .findFirst();
    }

    private Optional<Tree> naturalTree(BlockPos base) {
        var logs = connectedLogs(base);
        if (logs.stream().noneMatch(this::touchesNaturalLeaves)) {
            return Optional.empty();
        }
        var positions = logs.stream().map(SettlementScanner::position).toList();
        return Optional.of(new Tree(SettlementScanner.position(base), positions, itemId(level.getBlockState(base))));
    }

    private List<BlockPos> connectedLogs(BlockPos base) {
        var found = new ArrayList<BlockPos>();
        Set<BlockPos> visited = new HashSet<>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(base);
        visited.add(base);
        while (!queue.isEmpty() && found.size() < MAX_LOGS) {
            var pos = queue.poll();
            found.add(pos);
            BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1)).forEach(next -> {
                var candidate = next.immutable();
                boolean sameTree = Math.abs(candidate.getX() - base.getX()) <= MAX_TRUNK_SPREAD
                        && Math.abs(candidate.getZ() - base.getZ()) <= MAX_TRUNK_SPREAD;
                if (sameTree && visited.add(candidate) && level.getBlockState(candidate).is(BlockTags.LOGS)) {
                    queue.add(candidate);
                }
            });
        }
        return found;
    }

    private boolean touchesNaturalLeaves(BlockPos log) {
        for (var direction : Direction.values()) {
            var state = level.getBlockState(log.relative(direction));
            if (state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT)
                    && !state.getValue(LeavesBlock.PERSISTENT)) {
                return true;
            }
        }
        return false;
    }

    private static ResourceId itemId(BlockState state) {
        var item = BuiltInRegistries.ITEM.getKey(state.getBlock().asItem());
        return ResourceId.of(item.getNamespace(), item.getPath());
    }

    private static ResourceId wood(String path) {
        return ResourceId.of(ResourceId.DEFAULT_NAMESPACE, path);
    }

    private static BlockPos toBlockPos(Position position) {
        return new BlockPos(position.x(), position.y(), position.z());
    }
}
