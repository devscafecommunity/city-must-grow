package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * The village square before there is a town hall: a lectern, a cartography table and the village
 * board side by side, a few steps from the bell. The board is where the village is read and,
 * with no merchant of its own, where it trades: villagers do not trade on their own. The lectern is where players read the village
 * ({@link com.devscafe.citymustgrow.common.info.VillageLectern}) and gives it a librarian; the
 * table gives it a cartographer. The two decide every work but the hall itself, so a hamlet has
 * them from its first day instead of waiting for the hall that brings its own (RP.7).
 *
 * <p>Like the village chest, the pair is set only near a player (the center is entity-ticking) and
 * only with {@code mob_griefing} on, and is set again if it goes missing. Once the hall stands the
 * square is left as it is: the hall has its own.
 */
public final class VillageSquare {

    /** A lectern or a table this close to the center already serves the village. */
    static final int REACH = 6;
    private static final int HEIGHT = 2;
    /** Where the lectern may go, off the paths that meet at the bell, nearest first. */
    private static final List<BlockPos> SPOTS = List.of(
            new BlockPos(3, 0, 1), new BlockPos(-3, 0, -1), new BlockPos(1, 0, -3), new BlockPos(-1, 0, 3),
            new BlockPos(3, 0, -1), new BlockPos(-3, 0, 1), new BlockPos(1, 0, 3), new BlockPos(-1, 0, -3),
            new BlockPos(4, 0, 2), new BlockPos(-4, 0, -2), new BlockPos(2, 0, -4), new BlockPos(-2, 0, 4));
    private static final List<Integer> HEIGHTS = List.of(0, 1, -1, 2, -2);

    private VillageSquare() {
    }

    /** Sets what the square lacks; how many blocks were placed (none once the hall stands). */
    public static int furnish(ServerLevel level, Village village) {
        var center = new BlockPos(village.site().center().x(), village.site().center().y(), village.site().center().z());
        if (TownHall.built(village).isPresent() || !level.isPositionEntityTicking(center)
                || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return 0;
        }
        int placed = 0;
        var lectern = find(level, center, Blocks.LECTERN);
        if (lectern.isEmpty()) {
            lectern = SPOTS.stream().flatMap(spot -> HEIGHTS.stream().map(dy -> center.offset(spot).above(dy)))
                    .filter(pos -> free(level, pos))
                    .findFirst();
            if (lectern.isEmpty()) {
                return 0;
            }
            level.setBlockAndUpdate(lectern.get(), Blocks.LECTERN.defaultBlockState()
                    .setValue(LecternBlock.FACING, awayFrom(center, lectern.get())));
            placed++;
        }
        if (find(level, center, Blocks.CARTOGRAPHY_TABLE).isEmpty()) {
            var beside = lectern.get();
            var front = awayFrom(center, beside);
            var table = Stream.of(front.getClockWise(), front.getCounterClockWise(), front.getOpposite(), front)
                    .map(beside::relative)
                    .filter(pos -> free(level, pos))
                    .findFirst();
            if (table.isPresent()) {
                level.setBlockAndUpdate(table.get(), Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
                placed++;
            }
        }
        if (com.devscafe.citymustgrow.common.info.VillageBoardBlocks.bound()
                && find(level, center, com.devscafe.citymustgrow.common.info.VillageBoardBlocks.block()).isEmpty()) {
            var beside = lectern.get();
            var front = awayFrom(center, beside);
            // On the other side of the lectern from the table, if it is free.
            var board = Stream.of(front.getCounterClockWise(), front.getClockWise(), front.getOpposite(), front)
                    .map(beside::relative)
                    .filter(pos -> free(level, pos))
                    .findFirst();
            if (board.isPresent()) {
                level.setBlockAndUpdate(board.get(), com.devscafe.citymustgrow.common.info.VillageBoardBlocks.block().defaultBlockState()
                        .setValue(com.devscafe.citymustgrow.common.info.VillageBoardBlock.FACING, front));
                placed++;
            }
        }
        return placed;
    }

    /** The block of this kind nearest the center, within the square. */
    static Optional<BlockPos> find(ServerLevel level, BlockPos center, Block block) {
        return BlockPos.betweenClosedStream(center.offset(-REACH, -HEIGHT, -REACH), center.offset(REACH, HEIGHT, REACH))
                .filter(pos -> level.isLoaded(pos) && level.getBlockState(pos).is(block))
                .map(BlockPos::immutable)
                .min(java.util.Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(center)).thenComparing(BlockPos::asLong));
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /** The side of {@code spot} that looks away from the center: whoever reads stands there, facing the bell. */
    private static Direction awayFrom(BlockPos center, BlockPos spot) {
        int dx = spot.getX() - center.getX();
        int dz = spot.getZ() - center.getZ();
        return Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? Direction.EAST : Direction.WEST)
                : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
    }
}
