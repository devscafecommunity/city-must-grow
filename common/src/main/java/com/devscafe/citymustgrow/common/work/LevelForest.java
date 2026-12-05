package com.devscafe.citymustgrow.common.work;

import static com.devscafe.citymustgrow.common.work.WorldScan.itemId;
import static com.devscafe.citymustgrow.common.work.WorldScan.toBlockPos;

import com.devscafe.citymustgrow.api.ClaimArea;
import com.devscafe.citymustgrow.api.ClaimKind;
import com.devscafe.citymustgrow.api.Claims;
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
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * houses, fences or player builds are therefore never cut. A tree grown against a house is cut
 * only as far as its own wood goes: a log of another wood, or one touching anything built (planks,
 * glass, stone bricks, a door...), belongs to the house and stops the cut there (playtest: a
 * builder took a house's beams along with the tree beside it). Trees near anything built, or
 * that a claim check protects, are left alone too. Only loaded chunks are looked at, and breaking
 * respects the {@code mob_griefing} game rule like other villager block changes.
 */
public final class LevelForest implements Forest {

    private static final int MAX_LOGS = 64;
    private static final int MAX_TRUNK_SPREAD = 4;
    /** Saplings are planted at least this far from any other tree or sapling. */
    static final int SPACING = 2;
    /** Trees closer than this to anything built are left alone. */
    static final int BUILD_CLEARANCE = 2;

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
    public Stream<Tree> treesNear(Position around, int radius) {
        var center = toBlockPos(around);
        return WorldScan.columnsByDistance(level, center, radius)
                .map(this::trunkBase)
                .flatMap(Optional::stream)
                .map(this::naturalTree)
                .flatMap(Optional::stream);
    }

    @Override
    public Optional<ResourceId> fell(Position log) {
        var pos = toBlockPos(log);
        BlockState state = level.getBlockState(pos);
        if (!state.is(BlockTags.LOGS) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return Optional.empty();
        }
        level.destroyBlock(pos, false);
        return Optional.of(itemId(state.getBlock()));
    }

    /**
     * Always replants, spaced out: where the tree stood if no other tree or sapling grows within
     * {@link #SPACING} blocks of it, else at the nearest such spot around it, else where it stood.
     * Woods are thinned this way rather than thickened into dark thickets where monsters spawn.
     */
    @Override
    public void replant(Tree tree) {
        var sapling = SAPLINGS.get(tree.wood());
        if (sapling == null || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return;
        }
        var base = toBlockPos(tree.base());
        var spot = BlockPos.betweenClosedStream(base.offset(-SPACING - 1, -1, -SPACING - 1), base.offset(SPACING + 1, 1, SPACING + 1))
                .map(BlockPos::immutable)
                .filter(this::canPlant)
                .filter(this::spaced)
                .min(Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(base)).thenComparing(Comparator.naturalOrder()))
                .or(() -> Optional.of(base).filter(this::canPlant));
        spot.ifPresent(pos -> level.setBlockAndUpdate(pos, sapling.defaultBlockState()));
    }

    private boolean canPlant(BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).is(BlockTags.DIRT)
                && !level.getBlockState(pos.below()).is(Blocks.DIRT_PATH) && level.getBlockState(pos.above()).isAir();
    }

    /** No trunk nor sapling within {@link #SPACING} blocks. */
    private boolean spaced(BlockPos pos) {
        return BlockPos.betweenClosedStream(pos.offset(-SPACING, -1, -SPACING), pos.offset(SPACING, 2, SPACING))
                .noneMatch(near -> {
                    var state = level.getBlockState(near);
                    return state.is(BlockTags.LOGS) || state.is(BlockTags.SAPLINGS);
                });
    }

    // ---- tree recognition ----------------------------------------------------------------------

    /**
     * The lowest log of a trunk in this column: a log standing on soil, within the village's
     * height band. Scanning (not the heightmap) also finds trees under overhangs and roofs.
     */
    private Optional<BlockPos> trunkBase(BlockPos column) {
        return WorldScan.lowestInColumn(column, pos -> level.getBlockState(pos).is(BlockTags.LOGS)
                && level.getBlockState(pos.below()).is(BlockTags.DIRT));
    }

    private Optional<Tree> naturalTree(BlockPos base) {
        if (!isWild(base, level.getBlockState(base).getBlock()) || builtNear(base)) {
            return Optional.empty();
        }
        var logs = connectedLogs(base);
        if (logs.stream().noneMatch(this::touchesNaturalLeaves)
                || logs.stream().anyMatch(log -> !claimsAllow(log))) {
            return Optional.empty();
        }
        var positions = logs.stream().map(SettlementScanner::position).toList();
        return Optional.of(new Tree(SettlementScanner.position(base), positions, itemId(level.getBlockState(base).getBlock())));
    }

    private boolean claimsAllow(BlockPos pos) {
        return Claims.allowed(ClaimKind.FELL_TREE,
                ClaimArea.block(level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ()));
    }

    /**
     * Something built within {@link #BUILD_CLEARANCE} blocks of the trunk's foot (and up to head
     * height): a tree in somebody's garden or against their house is theirs, not the woods'.
     */
    private boolean builtNear(BlockPos base) {
        return BlockPos.betweenClosedStream(base.offset(-BUILD_CLEARANCE, -1, -BUILD_CLEARANCE),
                        base.offset(BUILD_CLEARANCE, 3, BUILD_CLEARANCE))
                .anyMatch(pos -> isBuilt(level.getBlockState(pos)));
    }

    private static boolean isBuilt(BlockState state) {
        return state.is(BlockTags.PLANKS) || state.is(BlockTags.DOORS) || state.is(BlockTags.FENCES)
                || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.WALLS) || state.is(BlockTags.STAIRS)
                || state.is(BlockTags.SLABS) || state.is(BlockTags.BEDS) || state.is(BlockTags.WOOL)
                || state.is(BlockTags.STONE_BRICKS) || state.is(BlockTags.CANDLES) || state.is(BlockTags.SIGNS)
                || state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE) || state.is(Blocks.BELL)
                || state.is(Blocks.CHEST) || state.is(Blocks.BARREL) || state.is(Blocks.CRAFTING_TABLE)
                || state.is(Blocks.FURNACE) || state.is(Blocks.TORCH) || state.is(Blocks.LANTERN)
                || state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.BRICKS) || state.is(Blocks.HAY_BLOCK) || state.is(Blocks.COMPOSTER);
    }

    private List<BlockPos> connectedLogs(BlockPos base) {
        var found = new ArrayList<BlockPos>();
        Set<BlockPos> visited = new HashSet<>();
        var queue = new ArrayDeque<BlockPos>();
        var wood = level.getBlockState(base).getBlock();
        queue.add(base);
        visited.add(base);
        while (!queue.isEmpty() && found.size() < MAX_LOGS) {
            var pos = queue.poll();
            found.add(pos);
            BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1)).forEach(next -> {
                var candidate = next.immutable();
                boolean sameTree = Math.abs(candidate.getX() - base.getX()) <= MAX_TRUNK_SPREAD
                        && Math.abs(candidate.getZ() - base.getZ()) <= MAX_TRUNK_SPREAD;
                if (sameTree && visited.add(candidate) && isWild(candidate, wood)) {
                    queue.add(candidate);
                }
            });
        }
        return found;
    }

    /**
     * A log of the tree's own wood with nothing built around it: next to it only air, logs,
     * leaves, plants and natural ground. A log touching planks, glass or any other made block is
     * part of a build.
     */
    private boolean isWild(BlockPos log, Block wood) {
        if (!level.getBlockState(log).is(wood)) {
            return false;
        }
        for (var direction : Direction.values()) {
            if (!isNatural(level.getBlockState(log.relative(direction)))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isNatural(BlockState state) {
        return state.isAir() || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAPLINGS)
                || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SNOW) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.VINE) || state.is(Blocks.COCOA) || state.is(Blocks.BEE_NEST)
                || state.is(Blocks.MOSS_CARPET) || state.is(Blocks.MANGROVE_ROOTS)
                || (state.canBeReplaced() && !state.is(BlockTags.WOOL_CARPETS));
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

    private static ResourceId wood(String path) {
        return ResourceId.of(ResourceId.DEFAULT_NAMESPACE, path);
    }
}
