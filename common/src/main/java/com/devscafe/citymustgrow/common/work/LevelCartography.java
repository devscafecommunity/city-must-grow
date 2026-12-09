package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.LevelFootpaths;
import com.devscafe.citymustgrow.common.defense.VillageOutline;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.planning.Bridges;
import com.devscafe.citymustgrow.core.planning.Streets;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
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
 * surface; then its main street, from the square to the gates ({@link LevelStreets}); then its
 * wall ({@link Walls}), column by column on natural ground, leaving the gateways and every way
 * that crosses it open. Each block is paid from the village's stock when
 * laid; a village short of material waits.
 */
public final class LevelCartography {

    /** The bridges are planned again this often (new buildings, new paths). */
    static final long PLAN_EVERY = GameTime.TICKS_PER_DAY;
    /** Whether there is work is looked at again this often, per village. */
    static final long LOOK_EVERY = 200;
    /** The village's outline (and so its wall) is drawn again this often. */
    static final long OUTLINE_EVERY = 1_200;
    /** Ways crossing the ring needed for them to be its only gates. */
    static final int MIN_WAY_GATES = 2;
    /** The most a column is raised to stand as high as its neighbour up a slope. */
    static final int MAX_STEP = 2;

    private final ServerLevel level;
    private final LevelFootpaths footpaths;
    private final Map<VillageId, List<Position>> bridges = new HashMap<>();
    private final Map<VillageId, Long> plannedAt = new HashMap<>();
    private final Map<VillageId, Long> lookedAt = new HashMap<>();
    private final Map<VillageId, Boolean> hasWork = new HashMap<>();
    private final Map<VillageId, List<Position>> walls = new HashMap<>();
    /** One gate for each gap of the village's ring: where its main street leads. */
    private final Map<VillageId, List<Position>> gates = new HashMap<>();
    /** The ring's columns no way crosses: the main street never runs over them. */
    private final Map<VillageId, List<Position>> closed = new HashMap<>();
    private final LevelStreets streets;
    private final StreetsSavedData paved;
    private final Map<VillageId, Long> outlinedAt = new HashMap<>();
    /** Villages whose first wall (round the town hall) was looked at this run. */
    private final Set<VillageId> legacyChecked = new HashSet<>();
    private final WallsSavedData built;
    /** Saves a village whose stock changed (material back from a column taken down). */
    private final Consumer<Village> villages;
    /** Whether a need of the village asks for a work now (its wall, bridges); everything, till someone says. */
    private BiPredicate<Village, VillageWork> ordered = (village, work) -> true;

    public LevelCartography(ServerLevel level) {
        this(level, village -> { });
    }

    public LevelCartography(ServerLevel level, Consumer<Village> villages) {
        this.level = level;
        this.footpaths = new LevelFootpaths(level);
        this.built = level.getDataStorage().computeIfAbsent(WallsSavedData.TYPE);
        this.villages = villages;
        this.streets = new LevelStreets(level, footpaths);
        this.paved = StreetsSavedData.of(level);
    }

    /** The village's main street, planned to its gates ({@link LevelStreets#streetOf}). */
    List<Position> streetOf(Village village) {
        return streets.streetOf(village, () -> {
            wallOf(village);
            return gates.getOrDefault(village.id(), List.of());
        }, () -> {
            wallOf(village);
            return closed.getOrDefault(village.id(), List.of());
        });
    }

    /** The building of {@code removable} in the way of the village's main street, if one alone is ({@link LevelStreets#inTheWay}). */
    public Optional<Lot> inTheStreetsWay(Village village, List<Lot> removable) {
        wallOf(village);
        return streets.inTheWay(village, removable, gates.getOrDefault(village.id(), List.of()),
                closed.getOrDefault(village.id(), List.of()));
    }

    /** A building came down on {@code freed}: the main street, planned again, is trodden across it at once ({@link LevelStreets#tread}). */
    public int openStreetOver(Village village, Lot freed) {
        return streets.tread(streetOf(village), freed);
    }

    /** Blocks of the main street the village's level calls for that are still to pave. */
    public int streetsMissing(Village village) {
        if (LevelStreets.pavingOf(village).isEmpty() || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return 0;
        }
        return streets.missing(village, streetOf(village));
    }

    /**
     * The wall, the bridges and the main street are answers of the village's needs
     * ({@link VillageWork#WALL}, {@link VillageWork#BRIDGES}, {@link VillageWork#STREETS}): the cartographer lays them only while {@code ordered} says a need
     * asks for them.
     */
    public LevelCartography orderedBy(BiPredicate<Village, VillageWork> ordered) {
        this.ordered = ordered;
        return this;
    }

    /** Columns of bridge deck the village's footpaths still need over water. */
    public int bridgesMissing(Village village) {
        return (int) bridgesOf(village).stream().map(LevelCartography::pos).filter(footpaths::isOpenWater).count();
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
            var points = VillageOutline.points(level, village);
            // RP.6: the gates are where the village's ways cross the ring; only a village with
            // fewer than two such crossings gets gateways cut on the axes through its center.
            var whole = Walls.outline(points, village.site().center(), false);
            var crossed = whole.stream().filter(this::isCrossed).toList();
            var wall = crossed.size() >= MIN_WAY_GATES ? whole : Walls.outline(points, village.site().center());
            walls.put(village.id(), wall);
            // Its gates: the gaps of the ring (the gateways cut on the axes) and where its ways cross it.
            var standing = Set.copyOf(wall);
            var open = Set.copyOf(crossed);
            closed.put(village.id(), wall.stream().filter(column -> !open.contains(column)).toList());
            gates.put(village.id(), Streets.gates(Stream.concat(crossed.stream(),
                    whole.stream().filter(column -> !standing.contains(column))).toList()));
            if (!wall.isEmpty() && takeDownLeftovers(village, Set.copyOf(wall))) {
                villages.accept(village);
            }
        }
        return walls.getOrDefault(village.id(), List.of());
    }

    /** Whether a way runs across the ring's column (a footpath, the paved street): it is a gate. */
    private boolean isCrossed(Position column) {
        var base = new BlockPos(column.x(), level.getMinY(), column.z());
        if (!level.isLoaded(base)) {
            return false;
        }
        var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base).below();
        var state = level.getBlockState(top);
        return state.is(Blocks.DIRT_PATH) || paved.isStreet(top) && StreetsSavedData.isPaving(state);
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

    /**
     * Whether the village's wall is closed: it has built some of it, and no column of the style of
     * its level is left to build where the world is loaded (whatever its stock can pay). A village
     * that rises to a level with a stronger wall has it open again until it is rebuilt.
     */
    public boolean wallClosed(Village village) {
        var style = Walls.styleFor(VillageLevel.of(village));
        if (style.isEmpty() || built.columns(village.id()).isEmpty()) {
            return false;
        }
        var wall = wallOf(village);
        var ring = Set.copyOf(wall);
        return !wall.isEmpty() && wall.stream().noneMatch(column -> wallSpot(column, style.get(), ring).isPresent());
    }

    /** The next block to lay, nearest {@code near}: a bridge's deck first, then the main street, else the wall. */
    public Optional<Position> next(Village village, BlockPos near) {
        if (!VillageLevel.hasTownHall(village) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return Optional.empty();
        }
        Comparator<BlockPos> nearest = Comparator.comparingDouble((BlockPos at) -> at.distSqr(near))
                .thenComparing(Comparator.naturalOrder());
        if (ordered.test(village, VillageWork.BRIDGES) && Bridges.cost(village.stockpile()).isPresent()) {
            var deck = bridgesOf(village).stream().map(LevelCartography::pos).filter(footpaths::isOpenWater).min(nearest);
            if (deck.isPresent()) {
                return deck.map(LevelCartography::position);
            }
        }
        // Drawn first: a village grown past its wall takes the old columns down even with no material.
        var wall = wallOf(village);
        if (ordered.test(village, VillageWork.STREETS)) {
            var block = streets.next(village, streetOf(village), near);
            if (block.isPresent()) {
                return block;
            }
        }
        var style = Walls.styleFor(VillageLevel.of(village))
                .filter(chosen -> Walls.cost(chosen, village.stockpile()).isPresent());
        if (style.isEmpty() || !ordered.test(village, VillageWork.WALL)) {
            return Optional.empty();
        }
        var ring = Set.copyOf(wall);
        return wall.stream()
                .flatMap(column -> wallSpot(column, style.get(), ring).stream())
                .min(nearest)
                .map(LevelCartography::position);
    }

    /**
     * Lays the block at {@code at} if it is still to be laid and the village can pay: a bridge's
     * deck or a column of wall. True if laid (the village must be saved).
     */
    public boolean build(Village village, Position at) {
        if (!VillageLevel.hasTownHall(village) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return false;
        }
        var pos = pos(at);
        if (bridgesOf(village).contains(at) && footpaths.isOpenWater(pos)) {
            if (!ordered.test(village, VillageWork.BRIDGES) || !Bridges.pay(village.stockpile())) {
                return false;
            }
            level.setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState());
            return true;
        }
        var street = streetOf(village);
        if (streets.isStreet(street, at)) {
            return ordered.test(village, VillageWork.STREETS) && streets.pave(village, street, at);
        }
        var style = Walls.styleFor(VillageLevel.of(village));
        var ring = Set.copyOf(wallOf(village));
        if (style.isEmpty() || !ring.contains(new Position(at.x(), 0, at.z())) || !ordered.test(village, VillageWork.WALL)) {
            return false;
        }
        var column = new Position(at.x(), 0, at.z());
        var spot = wallSpot(column, style.get(), ring);
        if (spot.filter(pos::equals).isEmpty()) {
            return false;
        }
        int height = heightOf(column, style.get(), pos, ring);
        // Every style.height() blocks cost one bill; the column as high as its neighbours costs more.
        int bills = (height + style.get().height() - 1) / style.get().height();
        var trial = new com.devscafe.citymustgrow.core.village.Stockpile();
        village.stockpile().snapshot().forEach(trial::deposit);
        for (int bill = 0; bill < bills; bill++) {
            if (!Walls.pay(style.get(), trial)) {
                return false;
            }
        }
        for (int bill = 0; bill < bills; bill++) {
            Walls.pay(style.get(), village.stockpile());
        }
        if (isWallBlock(level.getBlockState(pos))) {
            takeDown(village, pos); // RP.6: an older, lower or weaker column is rebuilt; its material back in stock
        }
        var block = switch (style.get()) {
            case PALISADE -> Blocks.OAK_FENCE;
            case STONE -> Blocks.COBBLESTONE_WALL;
            case BRICK -> Blocks.STONE_BRICK_WALL;
        };
        for (int up = 0; up < height; up++) {
            var place = pos.above(up);
            if (!level.getBlockState(place).isAir()) {
                level.removeBlock(place, false);
            }
            level.setBlockAndUpdate(place, block.defaultBlockState());
        }
        for (int up = 0; up < height; up++) {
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
     * way, a roof, a tree or water), with room for the wall above. A column of ours already
     * standing is done unless it is of a weaker style than the village's level calls for, or lower
     * than its neighbour up a slope (RP.6: a fence one block below the next lets a mob jump over):
     * then it is rebuilt where it stands.
     */
    private Optional<BlockPos> wallSpot(Position column, Walls.Style style, Set<Position> ring) {
        var base = new BlockPos(column.x(), level.getMinY(), column.z());
        if (!level.isLoaded(base)) {
            return Optional.empty();
        }
        var spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base);
        var ground = spot.below();
        if (isWallBlock(level.getBlockState(ground))) {
            var bottom = ground;
            while (isWallBlock(level.getBlockState(bottom.below()))) {
                bottom = bottom.below();
            }
            int standing = ground.getY() - bottom.getY() + 1;
            boolean weaker = rank(level.getBlockState(bottom)) < style.ordinal();
            int wanted = heightOf(column, style, bottom, ring);
            boolean room = Stream.iterate(spot, at -> at.above()).limit(Math.max(0, wanted - standing) + 1L)
                    .allMatch(this::replaceable);
            return (weaker || standing < wanted) && room && isNaturalGround(bottom.below())
                    ? Optional.of(bottom) : Optional.empty();
        }
        BlockState below = level.getBlockState(ground);
        if (!isNaturalGround(ground) || !level.getFluidState(ground).isEmpty() || !below.isFaceSturdy(level, ground, Direction.UP)) {
            return Optional.empty();
        }
        int height = heightOf(column, style, spot, ring);
        boolean room = Stream.iterate(spot, at -> at.above()).limit(height + 1L).allMatch(this::replaceable);
        return room ? Optional.of(spot) : Optional.empty();
    }

    /**
     * How high the column standing on {@code spot} must be: the style's height, plus how much
     * higher the ground is under a neighbouring column of the wall (at most {@link #MAX_STEP}).
     */
    private int heightOf(Position column, Walls.Style style, BlockPos spot, Set<Position> ring) {
        int step = 0;
        for (var side : Direction.Plane.HORIZONTAL) {
            var next = new Position(column.x() + side.getStepX(), 0, column.z() + side.getStepZ());
            if (!ring.contains(next)) {
                continue;
            }
            var nextBase = new BlockPos(next.x(), level.getMinY(), next.z());
            if (!level.isLoaded(nextBase)) {
                continue;
            }
            var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, nextBase).below();
            while (isWallBlock(level.getBlockState(top))) {
                top = top.below();
            }
            step = Math.max(step, top.getY() + 1 - spot.getY());
        }
        return style.height() + Math.min(MAX_STEP, Math.max(0, step));
    }

    /** Palisade 0, stone 1, brick 2: the order of {@link Walls.Style}. */
    private static int rank(BlockState state) {
        return state.is(Blocks.OAK_FENCE) ? Walls.Style.PALISADE.ordinal()
                : state.is(Blocks.COBBLESTONE_WALL) ? Walls.Style.STONE.ordinal() : Walls.Style.BRICK.ordinal();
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
