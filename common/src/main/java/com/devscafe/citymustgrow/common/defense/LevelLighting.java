package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.core.defense.Lamps;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The village's lamps in the world ({@link Lamps}). The spotter, on its rounds, marks the darkest
 * open spot near it with a fence post; the builder, between works, comes to the post and puts a
 * light on it (a torch, a lantern, a tall lantern post as the village grows), paid from the stock.
 * Posts go on natural ground only (never on a roof, a road or in a lot) and a few blocks apart, and
 * only where it is truly dark: a lamp nearby already lights the spot.
 */
public final class LevelLighting {

    /** The spotter looks this far around itself for a dark spot. */
    static final int LOOK_AROUND = 8;
    /** Posts waiting for their light stand at least this far apart (they give no light yet). */
    static final int POST_SPACING = 8;

    private final ServerLevel level;
    private final DefenseSavedData rosters;

    public LevelLighting(ServerLevel level) {
        this.level = level;
        this.rosters = level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE);
    }

    /** The posts waiting for a light. */
    public List<Position> marks(Village village) {
        return rosters.marks(village.id());
    }

    /** The village's lamps: those lit and the posts waiting for a light. */
    public int lamps(Village village) {
        return rosters.lamps(village.id()) + rosters.marks(village.id()).size();
    }

    /**
     * The darkest open spot within {@link #LOOK_AROUND} of {@code around} where a post could stand,
     * away from the posts already waiting; none where the world does not let villages build.
     */
    public Optional<BlockPos> darkSpot(Village village, BlockPos around) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return Optional.empty();
        }
        var pending = rosters.marks(village.id());
        var lots = village.plan().lots();
        return BlockPos.betweenClosedStream(around.offset(-LOOK_AROUND, 0, -LOOK_AROUND),
                        around.offset(LOOK_AROUND, 0, LOOK_AROUND))
                .map(column -> new BlockPos(column.getX(), 0, column.getZ()))
                .filter(level::isLoaded)
                .map(column -> level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column))
                .filter(this::canStandAPost)
                .filter(post -> outsideLots(lots, post))
                .filter(post -> pending.stream().noneMatch(mark -> near(mark, post, POST_SPACING)))
                .filter(post -> level.getBrightness(LightLayer.BLOCK, post) <= Lamps.DARK)
                .min(Comparator.comparingInt((BlockPos post) -> level.getBrightness(LightLayer.BLOCK, post))
                        .thenComparingDouble(post -> post.distSqr(around))
                        .thenComparing(Comparator.naturalOrder()));
    }

    /**
     * Marks {@code post} with a fence post for the builder to light, unless enough are waiting
     * already ({@link Lamps#marksMore}). True if marked.
     */
    public boolean mark(Village village, BlockPos post) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || !Lamps.marksMore(rosters.marks(village.id()).size())) {
            return false;
        }
        if (!level.getBlockState(post).isAir()) {
            level.removeBlock(post, false);
        }
        level.setBlockAndUpdate(post, Blocks.OAK_FENCE.defaultBlockState());
        rosters.mark(village.id(), new Position(post.getX(), post.getY(), post.getZ()));
        return true;
    }

    /** Marks the darkest open spot near {@code around} ({@link #darkSpot}, {@link #mark}); the post's position, if any. */
    public Optional<BlockPos> markDarkSpot(Village village, BlockPos around) {
        return darkSpot(village, around).filter(post -> mark(village, post));
    }

    /** The best lamp the village can pay for now, if any. */
    public Optional<Lamps.Style> affordable(Village village) {
        return Lamps.affordable(VillageLevel.of(village), village.stockpile());
    }

    /**
     * Lights the post at {@code mark}: pays from the stock and puts the light on it. A post that is
     * gone (a player took it), or with no room left above it for any lamp, is forgotten. True if a
     * lamp was lit (the village must be saved).
     */
    public boolean light(Village village, Position mark) {
        var post = new BlockPos(mark.x(), mark.y(), mark.z());
        if (!level.isLoaded(post) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return false;
        }
        if (!level.getBlockState(post).is(BlockTags.FENCES)) {
            rosters.unmark(village.id(), mark, false);
            return false;
        }
        if (!fits(post, Lamps.Style.TORCH_POST)) {
            // Something grew or was built over the post: no lamp will ever fit, and a mark that stays
            // would keep the builder coming back to it instead of raising the wall.
            rosters.unmark(village.id(), mark, false);
            return false;
        }
        var style = affordable(village).map(best -> fits(post, best) ? best : Lamps.Style.TORCH_POST);
        if (style.isEmpty() || !Lamps.pay(style.get(), village.stockpile())) {
            return false;
        }
        switch (style.get()) {
            case TORCH_POST -> level.setBlockAndUpdate(post.above(), Blocks.TORCH.defaultBlockState());
            case LANTERN_POST -> level.setBlockAndUpdate(post.above(), Blocks.LANTERN.defaultBlockState());
            case TALL_LANTERN -> {
                level.setBlockAndUpdate(post.above(), Blocks.OAK_FENCE.defaultBlockState());
                level.setBlockAndUpdate(post.above(2), Blocks.LANTERN.defaultBlockState());
            }
        }
        rosters.unmark(village.id(), mark, true);
        return true;
    }

    /** Whether the lamp has room above its post. */
    private boolean fits(BlockPos post, Lamps.Style style) {
        int height = style == Lamps.Style.TALL_LANTERN ? 2 : 1;
        for (int up = 1; up <= height; up++) {
            if (!level.getBlockState(post.above(up)).isAir()) {
                return false;
            }
        }
        return true;
    }

    /** Natural, firm, dry ground with room for a post and someone walking by it. */
    private boolean canStandAPost(BlockPos post) {
        var ground = post.below();
        BlockState below = level.getBlockState(ground);
        return level.getFluidState(ground).isEmpty() && below.isFaceSturdy(level, ground, Direction.UP)
                && (below.is(BlockTags.DIRT) || below.is(BlockTags.SAND) || below.is(BlockTags.BASE_STONE_OVERWORLD))
                && !below.is(Blocks.DIRT_PATH)
                && replaceable(post) && replaceable(post.above()) && replaceable(post.above(2));
    }

    private boolean replaceable(BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty());
    }

    private static boolean outsideLots(List<Lot> lots, BlockPos post) {
        return lots.stream().noneMatch(lot -> post.getX() >= lot.origin().x() - 1 && post.getX() <= lot.maxX() + 1
                && post.getZ() >= lot.origin().z() - 1 && post.getZ() <= lot.maxZ() + 1);
    }

    private static boolean near(Position mark, BlockPos post, int distance) {
        long dx = mark.x() - post.getX();
        long dz = mark.z() - post.getZ();
        return dx * dx + dz * dz < (long) distance * distance;
    }
}
