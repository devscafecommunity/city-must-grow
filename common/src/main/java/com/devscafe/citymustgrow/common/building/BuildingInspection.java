package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * The look a builder takes at a finished building (R2.8): its door stands whole (both halves), its
 * beds too (head and foot), its roof is closed (the template's top layer is all there) and its door
 * opens onto a way (a path, ground footpaths do not pave, or the plaza). What is wrong is reported;
 * missing blocks are put back by the village's repairs.
 */
public final class BuildingInspection {

    public enum Problem {
        /** A door half is missing. */
        DOOR,
        /** A bed half is missing. */
        BED,
        /** A block of the roof is missing. */
        ROOF,
        /** Nothing to walk on out of the door: no path, and the plaza is not right there. */
        PATH
    }

    /** What was found, and where the building's door is (its lower half), if it has one standing. */
    public record Report(Set<Problem> problems, Optional<BlockPos> door) {

        public boolean sound() {
            return problems.isEmpty();
        }

        /** Whether blocks are missing that a repair puts back. */
        public boolean missingBlocks() {
            return problems.contains(Problem.DOOR) || problems.contains(Problem.BED) || problems.contains(Problem.ROOF);
        }
    }

    /** The door is on the plaza when it is this close to the village center. */
    private static final int PLAZA_REACH = LevelFootpaths.PLAZA_RADIUS + 2;

    private BuildingInspection() {
    }

    public static Report inspect(ServerLevel level, TemplateBlueprints.Loaded loaded, Lot lot, int rotation, Position center) {
        var blueprint = loaded.blueprint();
        var problems = EnumSet.noneOf(Problem.class);
        int roof = blueprint.placements().stream().filter(placement -> placement.kind().builds())
                .filter(placement -> blueprint.items().containsKey(placement.state()))
                .mapToInt(Placement::y).max().orElse(Integer.MIN_VALUE);
        BlockPos door = null;
        for (var placement : blueprint.placements()) {
            if (!placement.kind().builds()) {
                continue;
            }
            var wanted = loaded.palette().get(placement.state());
            var at = Orientation.place(lot, blueprint, rotation, placement);
            var pos = new BlockPos(at.x(), at.y(), at.z());
            var current = level.getBlockState(pos);
            boolean there = current.is(wanted.getBlock());
            if (wanted.getBlock() instanceof DoorBlock) {
                if (!there) {
                    problems.add(Problem.DOOR);
                } else if (wanted.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && door == null) {
                    door = pos;
                }
            } else if (wanted.getBlock() instanceof BedBlock && !there) {
                problems.add(Problem.BED);
            } else if (placement.y() == roof && blueprint.items().containsKey(placement.state()) && !there
                    && (current.isAir() || current.canBeReplaced())) {
                problems.add(Problem.ROOF);
            }
        }
        if (door != null && !walkable(level, door, lot, center)) {
            problems.add(Problem.PATH);
        }
        return new Report(problems, Optional.ofNullable(door));
    }

    /**
     * Whether one can walk out of the door: in front of it (on the side away from the middle of the
     * lot) the ground is a path, or ground footpaths leave as it is (sand, stone, planks), or the
     * plaza is right there.
     */
    private static boolean walkable(ServerLevel level, BlockPos door, Lot lot, Position center) {
        if (Math.abs(door.getX() - center.x()) <= PLAZA_REACH && Math.abs(door.getZ() - center.z()) <= PLAZA_REACH) {
            return true;
        }
        var ground = door.relative(outward(level, door, lot)).below();
        var state = level.getBlockState(ground);
        return !state.isAir() && (state.is(Blocks.DIRT_PATH) || state.is(Blocks.GRAVEL) || !state.is(BlockTags.DIRT));
    }

    /** Which way out of the door is outside: along its facing, away from the middle of the lot. */
    private static Direction outward(ServerLevel level, BlockPos door, Lot lot) {
        var facing = level.getBlockState(door).getValue(DoorBlock.FACING);
        double middleX = lot.origin().x() + (lot.width() - 1) / 2.0;
        double middleZ = lot.origin().z() + (lot.depth() - 1) / 2.0;
        double away = facing.getStepX() * (door.getX() - middleX) + facing.getStepZ() * (door.getZ() - middleZ);
        return away >= 0 ? facing : facing.getOpposite();
    }

    /**
     * Hangs the village's banner, in its colour, on the wall beside the door, outside (R2.13); false
     * if there is no wall there for it. Set without neighbour updates, like the building.
     */
    public static boolean hangBanner(ServerLevel level, BlockPos door, Lot lot, String colour) {
        var banner = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getOptional(net.minecraft.resources.Identifier.withDefaultNamespace(colour + "_wall_banner"))
                .filter(block -> block instanceof WallBannerBlock);
        if (banner.isEmpty()) {
            return false;
        }
        var outward = outward(level, door, lot);
        // Outside first, beside the door's top half then its bottom one; inside only if outside has no wall.
        for (var facing : new Direction[] {outward, outward.getOpposite()}) {
            for (var height : new BlockPos[] {door.above(), door}) {
                for (var side : new Direction[] {facing.getClockWise(), facing.getCounterClockWise()}) {
                    var spot = height.relative(side).relative(facing);
                    BlockState state = banner.get().defaultBlockState().setValue(WallBannerBlock.FACING, facing);
                    if (level.getBlockState(spot).isAir() && state.canSurvive(level, spot)) {
                        level.setBlock(spot, state, Block.UPDATE_CLIENTS);
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
