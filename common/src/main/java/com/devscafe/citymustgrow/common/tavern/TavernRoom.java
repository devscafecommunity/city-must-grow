package com.devscafe.citymustgrow.common.tavern;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Where people may be in a tavern's taproom («taberna viva»), read from the blocks as they stand:
 * the chairs (a stair beside a table, a slab, on the keeper's floor) where companions sit,
 * facing their table; and the free floor, away from the door and the bar, where the bands' men and
 * the travellers stand, those beside a table first. Read again whenever the tavern is seen to, so a
 * tavern a player furnished otherwise still seats its people as best it can.
 */
public final class TavernRoom {

    /** A free spot this close to a door is left free: the way in. */
    private static final int DOORWAY = 2;
    /** Nor this close to the keeper: the bar. */
    private static final double BAR = 2.5;

    /** A chair: where one sits and the table (a slab: the generator's are ledges, top slabs) they face. */
    public record Chair(BlockPos at, BlockPos table) {

        /** The direction from the chair to its table. */
        public Direction facing() {
            return Direction.getApproximateNearest(table.getX() - at.getX(), 0, table.getZ() - at.getZ());
        }
    }

    /** The tavern's chairs and its free floor, each in a fixed order. */
    public record Spots(List<Chair> chairs, List<BlockPos> floor) {

        public static final Spots NONE = new Spots(List.of(), List.of());

        public Spots {
            chairs = List.copyOf(chairs);
            floor = List.copyOf(floor);
        }
    }

    private TavernRoom() {
    }

    /** The spots of {@code tavern}'s taproom, on its keeper's floor. */
    public static Spots of(ServerLevel level, TavernPlaces.Tavern tavern) {
        var lot = tavern.lot();
        int y = floor(level, tavern.keeper());
        var chairs = new ArrayList<Chair>();
        var floor = new ArrayList<BlockPos>();
        var doors = new ArrayList<BlockPos>();
        var tables = new ArrayList<BlockPos>();
        for (int x = lot.origin().x(); x <= lot.maxX(); x++) {
            for (int z = lot.origin().z(); z <= lot.maxZ(); z++) {
                var at = new BlockPos(x, y, z);
                var state = level.getBlockState(at);
                if (state.getBlock() instanceof DoorBlock) {
                    doors.add(at);
                } else if (state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) != SlabType.DOUBLE) {
                    tables.add(at);
                }
            }
        }
        for (int x = lot.origin().x() + 1; x < lot.maxX(); x++) {
            for (int z = lot.origin().z() + 1; z < lot.maxZ(); z++) {
                var at = new BlockPos(x, y, z);
                var state = level.getBlockState(at);
                if (state.getBlock() instanceof StairBlock) {
                    table(at, tables).ifPresent(table -> chairs.add(new Chair(at, table)));
                    continue;
                }
                boolean free = state.isAir() && level.getBlockState(at.above()).isAir()
                        && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP);
                if (free && !at.getCenter().closerThan(tavern.keeper().getCenter(), BAR)
                        && doors.stream().noneMatch(door -> door.distManhattan(at) <= DOORWAY)) {
                    floor.add(at);
                }
            }
        }
        // By a table first, then by place: the same spots every time.
        floor.sort(Comparator.comparingInt((BlockPos at) -> nearest(at, tables)).thenComparingInt(BlockPos::getX)
                .thenComparingInt(BlockPos::getZ));
        return new Spots(chairs, spaced(floor));
    }

    /** How far up or down from the keeper's place its floor is looked for. */
    private static final int REACH = 3;

    /**
     * The level the keeper stands on, from their place: down through air to the first block with
     * ground under it, up out of a solid block (a place marked a step above or below the floor).
     */
    static int floor(ServerLevel level, BlockPos keeper) {
        var at = keeper;
        for (int step = 0; step < REACH && !level.getBlockState(at).isAir(); step++) {
            at = at.above();
        }
        for (int step = 0; step < REACH && level.getBlockState(at.below()).isAir(); step++) {
            at = at.below();
        }
        return at.getY();
    }

    /** The table a stair at {@code at} stands beside, if it is a chair. */
    private static Optional<BlockPos> table(BlockPos at, List<BlockPos> tables) {
        return Direction.Plane.HORIZONTAL.stream().map(at::relative).filter(tables::contains).findFirst();
    }

    private static int nearest(BlockPos at, List<BlockPos> tables) {
        return tables.stream().mapToInt(table -> table.distManhattan(at)).min().orElse(Integer.MAX_VALUE);
    }

    /** No two people stand side by side: each spot kept is no neighbour of one kept before it. */
    private static List<BlockPos> spaced(List<BlockPos> floor) {
        var kept = new ArrayList<BlockPos>();
        for (var at : floor) {
            if (kept.stream().noneMatch(other -> other.distManhattan(at) <= 1)) {
                kept.add(at);
            }
        }
        return kept;
    }
}
