package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageTier;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;

/** The village's heart ({@code citymustgrow:town_hall}): where everyone gathers once it is built. */
public final class TownHall {

    public static final ResourceId ID = VillageTier.TOWN_HALL;

    private TownHall() {
    }

    /** The town hall's lot, once built (not while under construction). */
    public static Optional<Lot> built(Village village) {
        var underway = village.construction().map(Construction::lot);
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(ID))
                .filter(lot -> underway.map(building -> !building.equals(lot)).orElse(true))
                .findFirst();
    }

    /** The middle of the built town hall, a block above its ground. */
    public static Optional<Position> middle(Village village) {
        return built(village).map(lot -> new Position(lot.origin().x() + lot.width() / 2, lot.origin().y() + 1,
                lot.origin().z() + lot.depth() / 2));
    }

    /**
     * The hall is finished: the village bell moves in, to the free floor spot closest to the hall's
     * middle, and the village centers there from now on (its meeting point). The old bell, if the
     * center was one, is taken down. Empty, and nothing changes, if the hall has no free floor.
     */
    public static Optional<BlockPos> moveBellInto(ServerLevel level, Village village, Lot hall) {
        var middle = new BlockPos(hall.origin().x() + hall.width() / 2, hall.origin().y() + 1,
                hall.origin().z() + hall.depth() / 2);
        var spot = BlockPos.betweenClosedStream(new BlockPos(hall.origin().x() + 1, hall.origin().y() + 1, hall.origin().z() + 1),
                        new BlockPos(hall.maxX() - 1, hall.origin().y() + 3, hall.maxZ() - 1))
                .map(BlockPos::immutable)
                .filter(pos -> level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                        && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP))
                .min(Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(middle)).thenComparing(BlockPos::asLong));
        spot.ifPresent(bell -> {
            var center = village.site().center();
            var old = new BlockPos(center.x(), center.y(), center.z());
            if (level.getBlockState(old).getBlock() instanceof BellBlock) {
                level.removeBlock(old, false);
            }
            level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
            village.relocate(new Position(bell.getX(), bell.getY(), bell.getZ()));
        });
        return spot;
    }
}
