package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.common.storehouse.VillageChestBlocks;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Where the village chest lives. It is built by the bell (and follows it into the town hall), but
 * a village with a storehouse keeps it there: the first storehouse standing is the chest's home
 * from the day it is finished. A chest that is lost is built again by the bell, as always, and
 * walks back to the storehouse; with no storehouse left it simply stays by the bell.
 */
public final class ChestHome {

    private ChestHome() {
    }

    /** The storehouse the chest belongs in: the first one standing (not the one being built). */
    public static Optional<Lot> storehouse(Village village) {
        var underway = village.underway();
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(Storage.STOREHOUSE))
                .filter(lot -> underway.map(building -> !building.equals(lot)).orElse(true))
                .findFirst();
    }

    /** Moves the chest into the village's storehouse if it has one and the chest is elsewhere; where it went, if it moved. */
    public static Optional<BlockPos> settle(ServerLevel level, Village village) {
        return storehouse(village).flatMap(home -> moveInto(level, village, home));
    }

    /**
     * Moves the chest to the tidiest free floor spot of {@code home} ({@link TownHall#tidiness}: a
     * corner, else against a wall, never by a door or in a passage), the closest to its middle
     * among the tidiest, and the village remembers it there. Nothing happens if the village has no
     * chest standing, if it is already inside, or if the storehouse has no room or is not loaded.
     */
    public static Optional<BlockPos> moveInto(ServerLevel level, Village village, Lot home) {
        var chest = village.storehouse();
        if (chest.isEmpty()) {
            return Optional.empty();
        }
        var from = new BlockPos(chest.get().chest().x(), chest.get().chest().y(), chest.get().chest().z());
        var low = new BlockPos(home.origin().x(), home.origin().y(), home.origin().z());
        var high = new BlockPos(home.maxX(), home.origin().y(), home.maxZ());
        if (inside(home, from) || !level.isLoaded(from) || !level.isLoaded(low) || !level.isLoaded(high)
                || !level.getBlockState(from).is(VillageChestBlocks.block())) {
            return Optional.empty();
        }
        var middle = new BlockPos(home.origin().x() + home.width() / 2, home.origin().y() + 1,
                home.origin().z() + home.depth() / 2);
        var spot = BlockPos.betweenClosedStream(low.offset(1, 1, 1), high.offset(-1, FLOORS, -1))
                .map(BlockPos::immutable)
                .filter(pos -> TownHall.tidiness(level, pos).isPresent())
                .min(Comparator.comparingInt((BlockPos pos) -> TownHall.tidiness(level, pos).orElseThrow())
                        .thenComparingDouble(pos -> pos.distSqr(middle)).thenComparing(BlockPos::asLong));
        spot.ifPresent(to -> {
            level.removeBlock(from, false);
            level.setBlockAndUpdate(to, VillageChestBlocks.block().defaultBlockState());
            village.moveStorehouse(new Position(to.getX(), to.getY(), to.getZ()));
        });
        return spot;
    }

    /** How many blocks above its ground a storehouse is looked through for a floor. */
    private static final int FLOORS = 3;

    static boolean inside(Lot lot, BlockPos pos) {
        return pos.getX() >= lot.origin().x() && pos.getX() <= lot.maxX()
                && pos.getZ() >= lot.origin().z() && pos.getZ() <= lot.maxZ();
    }
}
