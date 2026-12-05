package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.LevelFootpaths;
import com.devscafe.citymustgrow.common.defense.VillageOutline;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.planning.Bridges;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageTier;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The cartographer's works in the world, once the village has its town hall: first the bridges
 * its footpaths need over water ({@link LevelFootpaths#bridges}), a plank deck at the water's
 * surface; then its wall ({@link Walls}), column by column on natural ground, leaving the
 * gateways and every way that crosses it open. Each block is paid from the village's stock when
 * laid; a village short of material waits.
 */
public final class LevelCartography {

    /** The bridges are planned again this often (new buildings, new paths). */
    static final long PLAN_EVERY = GameTime.TICKS_PER_DAY;
    /** Whether there is work is looked at again this often, per village. */
    static final long LOOK_EVERY = 200;
    /** The village's outline (and so its wall) is drawn again this often. */
    static final long OUTLINE_EVERY = 1_200;

    private final ServerLevel level;
    private final LevelFootpaths footpaths;
    private final Map<VillageId, List<Position>> bridges = new HashMap<>();
    private final Map<VillageId, Long> plannedAt = new HashMap<>();
    private final Map<VillageId, Long> lookedAt = new HashMap<>();
    private final Map<VillageId, Boolean> hasWork = new HashMap<>();
    private final Map<VillageId, List<Position>> walls = new HashMap<>();
    private final Map<VillageId, Long> outlinedAt = new HashMap<>();
    /** Villages whose first wall (round the town hall) was looked at this run. */
    private final Set<VillageId> legacyChecked = new HashSet<>();
    private final WallsSavedData built;
    /** Saves a village whose stock changed (material back from a column taken down). */
    private final Consumer<Village> villages;

    public LevelCartography(ServerLevel level) {
        this(level, village -> { });
    }

    public LevelCartography(ServerLevel level, Consumer<Village> villages) {
        this.level = level;
        this.footpaths = new LevelFootpaths(level);
        this.built = level.getDataStorage().computeIfAbsent(WallsSavedData.TYPE);
        this.villages = villages;
    }

    /**
     * The village's wall columns (gateways left out), round the whole village; drawn again now and
     * then, and then the columns it built that the wall no longer runs along (the village grew past
     * them, or the first wall boxed in the town hall) are taken down, their material back in stock.
     */
    List<Position> wallOf(Village village) {
        long now = level.getGameTime();
        var last = outlinedAt.get(village.id());
        if (last == null || now - last >= OUTLINE_EVERY || now < last) {
            outlinedAt.put(village.id(), now);
            var wall = Walls.outline(VillageOutline.points(level, village), village.site().center());
            walls.put(village.id(), wall);
            if (!wall.isEmpty() && takeDownLeftovers(village, Set.copyOf(wall))) {
                villages.accept(village);
            }
        }
        return walls.getOrDefault(village.id(), List.of());
    }

    private boolean takeDownLeftovers(Village village, Set<Position> wall) {
        boolean refunded = false;
        for (var column : built.columns(village.id())) {
            if (!wall.contains(new Position(column.x(), 0, column.z())) && level.isLoaded(pos(column))) {
                refunded |= takeDown(village, pos(column));
                built.remove(village.id(), column);
            }
        }
        if (legacyChecked.add(village.id())) {
            for (var column : Walls.legacyRing(village.plan().lots(), village.site().center())) {
                if (wall.contains(column)) {
                    continue;
                }
                var base = new BlockPos(column.x(), level.getMinY(), column.z());
                if (!level.isLoaded(base)) {
                    continue;
                }
                var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base).below();
                var bottom = top;
                while (isWallBlock(level.getBlockState(bottom.below()))) {
                    bottom = bottom.below();
                }
                if (isWallBlock(level.getBlockState(bottom)) && isNaturalGround(bottom.below())) {
                    refunded |= takeDown(village, bottom);
                }
            }
        }
        return refunded;
    }

    /** Takes down the wall column standing on {@code bottom}, its material back in stock. */
    private boolean takeDown(Village village, BlockPos bottom) {
        boolean refunded = false;
        for (var at = bottom; isWallBlock(level.getBlockState(at)); at = at.above()) {
            var block = level.getBlockState(at).getBlock();
            var item = block == Blocks.OAK_FENCE ? "oak_log" : block == Blocks.COBBLESTONE_WALL ? "cobblestone" : "stone_bricks";
            village.stockpile().deposit(ResourceId.parse(item), 1);
            level.removeBlock(at, false);
            refunded = true;
        }
        return refunded;
    }

    private static boolean isWallBlock(BlockState state) {
        return state.is(Blocks.OAK_FENCE) || state.is(Blocks.COBBLESTONE_WALL) || state.is(Blocks.STONE_BRICK_WALL);
    }

    private boolean isNaturalGround(BlockPos ground) {
        var below = level.getBlockState(ground);
        return (below.is(BlockTags.DIRT) || below.is(BlockTags.SAND) || below.is(BlockTags.BASE_STONE_OVERWORLD))
                && !below.is(Blocks.DIRT_PATH);
    }

    /** Whether the village has a work the cartographer can do and pay for now (looked at now and then). */
    public boolean hasWork(Village village) {
        long now = level.getGameTime();
        var last = lookedAt.get(village.id());
        if (last == null || now - last >= LOOK_EVERY || now < last) {
            lookedAt.put(village.id(), now);
            hasWork.put(village.id(), next(village, center(village)).isPresent());
        }
        return hasWork.getOrDefault(village.id(), false);
    }

    /** The next block to lay, nearest {@code near}: a bridge's deck first, else the wall. */
    public Optional<Position> next(Village village, BlockPos near) {
        if (!VillageTier.hasTownHall(village) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return Optional.empty();
        }
        Comparator<BlockPos> nearest = Comparator.comparingDouble((BlockPos at) -> at.distSqr(near))
                .thenComparing(Comparator.naturalOrder());
        if (Bridges.cost(village.stockpile()).isPresent()) {
            var deck = bridgesOf(village).stream().map(LevelCartography::pos).filter(footpaths::isOpenWater).min(nearest);
            if (deck.isPresent()) {
                return deck.map(LevelCartography::position);
            }
        }
        // Drawn first: a village grown past its wall takes the old columns down even with no material.
        var wall = wallOf(village);
        var style = Walls.styleFor(VillageTier.of(village))
                .filter(chosen -> Walls.cost(chosen, village.stockpile()).isPresent());
        if (style.isEmpty()) {
            return Optional.empty();
        }
        return wall.stream()
                .flatMap(column -> wallSpot(column, style.get()).stream())
                .min(nearest)
                .map(LevelCartography::position);
    }

    /**
     * Lays the block at {@code at} if it is still to be laid and the village can pay: a bridge's
     * deck or a column of wall. True if laid (the village must be saved).
     */
    public boolean build(Village village, Position at) {
        if (!VillageTier.hasTownHall(village) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return false;
        }
        var pos = pos(at);
        if (bridgesOf(village).contains(at) && footpaths.isOpenWater(pos)) {
            if (!Bridges.pay(village.stockpile())) {
                return false;
            }
            level.setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState());
            return true;
        }
        var style = Walls.styleFor(VillageTier.of(village));
        if (style.isEmpty() || !wallOf(village).contains(new Position(at.x(), 0, at.z()))) {
            return false;
        }
        var spot = wallSpot(new Position(at.x(), 0, at.z()), style.get());
        if (spot.filter(pos::equals).isEmpty() || !Walls.pay(style.get(), village.stockpile())) {
            return false;
        }
        var block = switch (style.get()) {
            case PALISADE -> Blocks.OAK_FENCE;
            case STONE -> Blocks.COBBLESTONE_WALL;
            case BRICK -> Blocks.STONE_BRICK_WALL;
        };
        for (int up = 0; up < style.get().height(); up++) {
            var place = pos.above(up);
            if (!level.getBlockState(place).isAir()) {
                level.removeBlock(place, false);
            }
            level.setBlockAndUpdate(place, block.defaultBlockState());
        }
        for (int up = 0; up < style.get().height(); up++) {
            var place = pos.above(up);
            level.setBlockAndUpdate(place, Block.updateFromNeighbourShapes(level.getBlockState(place), level, place));
        }
        built.add(village.id(), at);
        return true;
    }

    /** The planned bridge columns of the village, planned again once a day. */
    List<Position> bridgesOf(Village village) {
        long now = level.getGameTime();
        var last = plannedAt.get(village.id());
        if (last == null || now - last >= PLAN_EVERY || now < last) {
            plannedAt.put(village.id(), now);
            bridges.put(village.id(), footpaths.bridges(village));
        }
        return bridges.getOrDefault(village.id(), List.of());
    }

    /**
     * Where the wall's column goes, if it is still to be built: on firm natural ground (never on a
     * way, a roof, a tree or water), with room for the wall above. A column already walled (or
     * fenced) is done.
     */
    private Optional<BlockPos> wallSpot(Position column, Walls.Style style) {
        var base = new BlockPos(column.x(), level.getMinY(), column.z());
        if (!level.isLoaded(base)) {
            return Optional.empty();
        }
        var spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base);
        var ground = spot.below();
        BlockState below = level.getBlockState(ground);
        if (!isNaturalGround(ground) || !level.getFluidState(ground).isEmpty() || !below.isFaceSturdy(level, ground, Direction.UP)) {
            return Optional.empty();
        }
        boolean room = Stream.iterate(spot, at -> at.above()).limit(style.height() + 1L).allMatch(this::replaceable);
        return room ? Optional.of(spot) : Optional.empty();
    }

    private boolean replaceable(BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty());
    }

    private static BlockPos center(Village village) {
        return pos(village.site().center());
    }

    private static BlockPos pos(Position at) {
        return new BlockPos(at.x(), at.y(), at.z());
    }

    private static Position position(BlockPos pos) {
        return new Position(pos.getX(), pos.getY(), pos.getZ());
    }
}
