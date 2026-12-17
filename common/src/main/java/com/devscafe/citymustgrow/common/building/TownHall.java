package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.storehouse.VillageChestBlocks;
import com.devscafe.citymustgrow.core.app.GeneratedPlaces;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;

/**
 * The village's heart ({@code citymustgrow:town_hall}, grown later into a manor and a castle:
 * {@link VillageLevel#SEATS}): where everyone gathers once it is built.
 */
public final class TownHall {

    public static final ResourceId ID = VillageLevel.TOWN_HALL;

    private TownHall() {
    }

    /** The town hall's lot, of any grade (a manor, a castle), once built (not while under construction). */
    public static Optional<Lot> built(Village village) {
        return village.plan().lots().stream()
                .filter(lot -> VillageLevel.isTownHall(lot.building()))
                .filter(lot -> !village.isUnderway(lot))
                .findFirst();
    }

    /** The middle of the built town hall, a block above its ground. */
    public static Optional<Position> middle(Village village) {
        return built(village).map(lot -> new Position(lot.origin().x() + lot.width() / 2, lot.origin().y() + 1,
                lot.origin().z() + lot.depth() / 2));
    }

    /**
     * The hall is finished: the village bell moves in, to its tidiest floor spot ({@link #tidiness}:
     * a corner, else against a wall, never in a passage or by a door), the closest to the hall's
     * middle among the tidiest, else any free floor spot; the village centers there from now on
     * (its meeting point), and the warehouse chest follows. The old bell, if the center was one, is
     * taken down. Empty, and nothing changes, if the hall has no free floor. In a hall the generator
     * drew, only its inside counts ({@link #inside}).
     */
    public static Optional<BlockPos> moveBellInto(ServerLevel level, Village village, Lot hall) {
        var spot = bellSpot(level, village, hall);
        spot.ifPresent(bell -> {
            var center = village.site().center();
            var old = new BlockPos(center.x(), center.y(), center.z());
            // The bell of the square comes down; one the hall hangs itself (in its belfry) stays.
            boolean ofTheHall = old.getX() >= hall.origin().x() && old.getX() <= hall.maxX()
                    && old.getZ() >= hall.origin().z() && old.getZ() <= hall.maxZ();
            if (!ofTheHall && level.getBlockState(old).getBlock() instanceof BellBlock) {
                level.removeBlock(old, false);
            }
            level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
            village.relocate(new Position(bell.getX(), bell.getY(), bell.getZ()));
            moveChestBeside(level, village, hall, bell);
        });
        return spot;
    }

    /** Where the bell goes in the hall: the tidiest free floor spot inside it, else any. */
    static Optional<BlockPos> bellSpot(ServerLevel level, Village village, Lot hall) {
        var inside = inside(level, village, hall);
        var middle = new BlockPos(hall.origin().x() + hall.width() / 2, hall.origin().y() + 1,
                hall.origin().z() + hall.depth() / 2);
        var floor = BlockPos.betweenClosedStream(new BlockPos(hall.origin().x() + 1, hall.origin().y() + 1, hall.origin().z() + 1),
                        new BlockPos(hall.maxX() - 1, hall.origin().y() + 3, hall.maxZ() - 1))
                .map(BlockPos::immutable)
                .filter(inside)
                .filter(pos -> isFreeFloor(level, pos))
                .toList();
        Comparator<BlockPos> byMiddle = Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(middle))
                .thenComparing(BlockPos::asLong);
        return floor.stream()
                .filter(pos -> tidiness(level, pos).isPresent())
                .min(Comparator.comparingInt((BlockPos pos) -> tidiness(level, pos).orElseThrow()).thenComparing(byMiddle))
                .or(() -> floor.stream().min(byMiddle));
    }

    private static boolean isFreeFloor(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /**
     * The village chest follows the bell into the hall (playtest: the bell moved, the chest stayed
     * behind): it goes to the free floor spot beside the bell, and the village remembers it there.
     * Left where it is if the hall has no room, or if the village has a storehouse: the chest lives
     * there ({@link ChestHome}).
     */
    public static Optional<BlockPos> moveChestBeside(ServerLevel level, Village village, Lot hall, BlockPos bell) {
        var storehouse = village.storehouse();
        if (storehouse.isEmpty() || ChestHome.storehouse(village).isPresent()) {
            return Optional.empty(); // no chest, or it lives in the storehouse and stays there
        }
        var old = storehouse.get().chest();
        var from = new BlockPos(old.x(), old.y(), old.z());
        if (!level.isLoaded(from) || !level.getBlockState(from).is(VillageChestBlocks.block())
                || (insideHall(hall, from) && from.distSqr(bell) <= 8 && from.getY() == bell.getY())) {
            return Optional.empty();
        }
        var spot = BlockPos.betweenClosedStream(new BlockPos(hall.origin().x() + 1, bell.getY() - 1, hall.origin().z() + 1),
                        new BlockPos(hall.maxX() - 1, bell.getY() + 1, hall.maxZ() - 1))
                .map(BlockPos::immutable)
                .filter(pos -> !pos.equals(bell) && !pos.equals(bell.above()) && pos.getY() == bell.getY())
                .filter(pos -> pos.distSqr(bell) <= 8)
                .filter(inside(level, village, hall))
                .filter(pos -> tidiness(level, pos).isPresent())
                .min(Comparator.comparingInt((BlockPos pos) -> tidiness(level, pos).orElseThrow())
                        .thenComparingDouble(pos -> pos.distSqr(bell)).thenComparing(BlockPos::asLong));
        spot.ifPresent(to -> {
            level.removeBlock(from, false);
            level.setBlockAndUpdate(to, VillageChestBlocks.block().defaultBlockState());
            village.moveStorehouse(new Position(to.getX(), to.getY(), to.getZ()));
        });
        return spot;
    }

    /**
     * How tidy a floor spot is for the bell or the chest (lower is tidier), empty where it may not
     * go: it needs a free spot with room above and a firm floor, never next to a door nor in the
     * middle of a passage (open on two opposite sides only: it would block the way through, fifth
     * playtest). A corner (walls on two sides that meet) is tidiest, then against one wall, then
     * out in a room.
     */
    static OptionalInt tidiness(ServerLevel level, BlockPos pos) {
        if (!isFreeFloor(level, pos)) {
            return OptionalInt.empty();
        }
        var walls = new ArrayList<Direction>();
        for (var side : Direction.Plane.HORIZONTAL) {
            var beside = level.getBlockState(pos.relative(side));
            if (beside.is(BlockTags.DOORS)) {
                return OptionalInt.empty();
            }
            if (!beside.isAir() && !beside.getCollisionShape(level, pos.relative(side)).isEmpty()) {
                walls.add(side);
            }
        }
        boolean passage = walls.size() == 2 && walls.get(0).getOpposite() == walls.get(1);
        if (passage || walls.size() >= 3) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(walls.size() == 2 ? 0 : walls.size() == 1 ? 1 : 2);
    }

    /**
     * A bell standing somewhere untidy (in a passage, out in the middle) is moved, with the chest,
     * to the tidiest spot of the hall. True if it moved.
     */
    public static boolean tidy(ServerLevel level, Village village) {
        var hall = built(village);
        if (hall.isEmpty()) {
            return false;
        }
        var center = village.site().center();
        var bell = new BlockPos(center.x(), center.y(), center.z());
        if (!(level.getBlockState(bell).getBlock() instanceof BellBlock)) {
            return false;
        }
        level.removeBlock(bell, false);
        // A bell left outside a hall the generator drew (by a search of its lot, before) is never tidy.
        int here = inside(level, village, hall.get()).test(bell) ? tidiness(level, bell).orElse(Integer.MAX_VALUE)
                : Integer.MAX_VALUE;
        int best = bellSpot(level, village, hall.get()).flatMap(spot -> {
            var score = tidiness(level, spot);
            return score.isPresent() ? Optional.of(score.getAsInt()) : Optional.<Integer>empty();
        }).orElse(Integer.MAX_VALUE);
        if (best >= here) {
            level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
            return false;
        }
        var moved = moveBellInto(level, village, hall.get());
        if (moved.isEmpty()) {
            level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        }
        return moved.isPresent();
    }

    /**
     * The workstations of the trades that run the village (playtest RP.7): a lectern for its
     * librarian, who decides what it needs and whether it can pay; a cartography table for its
     * cartographer, who decides where it builds; a brewing stand for its cleric; and the strategist's
     * table, where it enlists guards past its founding garrison (the village sets its own: a hall is
     * what it takes to field more); and the village board, where it is read and, with no merchant,
     * trades (villagers do not trade on their own). Each goes to the
     * tidiest free floor spot of the hall ({@link #tidiness}), inside it if the generator drew it
     * ({@link #inside}), unless the hall already has one. Returns how many were placed (none if the
     * hall is full or not loaded).
     */
    public static int furnish(ServerLevel level, Village village, Lot hall) {
        var from = new BlockPos(hall.origin().x(), hall.origin().y(), hall.origin().z());
        var to = new BlockPos(hall.maxX(), hall.origin().y() + HALL_HEIGHT, hall.maxZ());
        if (!level.isLoaded(from) || !level.isLoaded(to)) {
            return 0;
        }
        var inside = inside(level, village, hall);
        int placed = 0;
        var stations = new java.util.ArrayList<Block>(java.util.List.of(Blocks.LECTERN, Blocks.CARTOGRAPHY_TABLE, Blocks.BREWING_STAND));
        if (com.devscafe.citymustgrow.common.defense.StrategistTableBlocks.bound()) {
            stations.add(com.devscafe.citymustgrow.common.defense.StrategistTableBlocks.block());
        }
        if (com.devscafe.citymustgrow.common.info.VillageBoardBlocks.bound()) {
            stations.add(com.devscafe.citymustgrow.common.info.VillageBoardBlocks.block());
        }
        for (var station : stations) {
            boolean present = BlockPos.betweenClosedStream(from, to)
                    .anyMatch(pos -> level.getBlockState(pos).is(station));
            if (present) {
                continue;
            }
            var middle = new BlockPos(hall.origin().x() + hall.width() / 2, hall.origin().y() + 1,
                    hall.origin().z() + hall.depth() / 2);
            var spot = BlockPos.betweenClosedStream(new BlockPos(hall.origin().x() + 1, hall.origin().y() + 1, hall.origin().z() + 1),
                            new BlockPos(hall.maxX() - 1, hall.origin().y() + 3, hall.maxZ() - 1))
                    .map(BlockPos::immutable)
                    .filter(inside)
                    .filter(pos -> tidiness(level, pos).isPresent())
                    .min(Comparator.comparingInt((BlockPos pos) -> tidiness(level, pos).orElseThrow())
                            .thenComparingDouble(pos -> pos.distSqr(middle)).thenComparing(BlockPos::asLong));
            if (spot.isPresent()) {
                var state = station.defaultBlockState();
                if (state.hasProperty(com.devscafe.citymustgrow.common.info.VillageBoardBlock.FACING)) {
                    // The board's notes face the middle of the hall, where people stand to read them.
                    int dx = middle.getX() - spot.get().getX();
                    int dz = middle.getZ() - spot.get().getZ();
                    state = state.setValue(com.devscafe.citymustgrow.common.info.VillageBoardBlock.FACING,
                            Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? net.minecraft.core.Direction.EAST : net.minecraft.core.Direction.WEST)
                                    : (dz >= 0 ? net.minecraft.core.Direction.SOUTH : net.minecraft.core.Direction.NORTH));
                }
                level.setBlockAndUpdate(spot.get(), state);
                placed++;
            }
        }
        return placed;
    }

    /**
     * Opens the shut gates of the town hall's ground floor: villagers open doors, never a gate, and
     * a castle's keep (where the bell is) stands behind the gates of its gatehouse. Returns how many
     * were opened (none if the hall is not loaded). The builder hangs them shut, as its blueprint
     * says; the blocks are what is checked and repaired, so an open gate is no missing block.
     */
    public static int openGates(ServerLevel level, Lot hall) {
        var from = new BlockPos(hall.origin().x(), hall.origin().y() + 1, hall.origin().z());
        var to = new BlockPos(hall.maxX(), hall.origin().y() + 3, hall.maxZ());
        if (!level.isLoaded(from) || !level.isLoaded(to)) {
            return 0;
        }
        int opened = 0;
        for (var pos : BlockPos.betweenClosed(from, to)) {
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof FenceGateBlock && !state.getValue(FenceGateBlock.OPEN)) {
                level.setBlock(pos.immutable(), state.setValue(FenceGateBlock.OPEN, true), Block.UPDATE_ALL);
                opened++;
            }
        }
        return opened;
    }

    /**
     * Where in the hall what belongs inside it may go. In a hall the generator drew, its inside
     * ({@link GeneratedPlaces#indoors}): its lot holds a path, posts and bushes, and the corners its
     * door's wing makes with its body, which a search of the lot takes for the tidiest spots. In a
     * hall raised from a template, or a house the village made its hall, anywhere on its lot.
     */
    static Predicate<BlockPos> inside(ServerLevel level, Village village, Lot hall) {
        var indoors = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE).of(village.id()).stream()
                .filter(done -> done.lot().equals(hall))
                .findFirst()
                .map(work -> GeneratedPlaces.indoors(hall, work.blueprint(), work.rotation()))
                .orElse(Set.of());
        return indoors.isEmpty() ? pos -> true : pos -> indoors.contains(new Position(pos.getX(), pos.getY(), pos.getZ()));
    }

    /** How high above its ground a hall is looked through for its workstations. */
    private static final int HALL_HEIGHT = 8;

    private static boolean insideHall(Lot hall, BlockPos pos) {
        return pos.getX() >= hall.origin().x() && pos.getX() <= hall.maxX()
                && pos.getZ() >= hall.origin().z() && pos.getZ() <= hall.maxZ();
    }
}
