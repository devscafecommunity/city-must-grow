package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.common.storehouse.VillageChestBlocks;
import com.devscafe.citymustgrow.core.app.GeneratedPlaces;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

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
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(Storage.STOREHOUSE))
                .filter(lot -> !village.isUnderway(lot))
                .findFirst();
    }

    /** Moves the chest into the village's storehouse if it has one and the chest is elsewhere; where it went, if it moved. */
    public static Optional<BlockPos> settle(ServerLevel level, Village village) {
        return storehouse(village).flatMap(home -> moveInto(level, village, home));
    }

    /**
     * Moves the chest into {@code home}, and the village remembers it there. A storehouse the
     * generator drew is stacked with goods to its walls: the chest takes the place of one of its
     * crates ({@link Anchor.Kind#STORAGE}), the one nearest its door that carries no lantern; with
     * none, the tidiest spot of the floor its door opens on (never the top of a stack of hay). In
     * any other, it goes to the tidiest free floor spot ({@link TownHall#tidiness}: a corner, else
     * against a wall, never by a door or in a passage), the closest to its middle among the
     * tidiest. Nothing happens if the village has no chest standing, if it is already inside, or
     * if the storehouse has no room or is not loaded.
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
        var places = places(level, village, home);
        var door = places.stream().filter(place -> place.kind() == Anchor.Kind.ENTRANCE).map(place -> at(place.at())).findFirst();
        int lowest = door.map(BlockPos::getY).orElse(home.origin().y() + 1);
        int highest = door.map(BlockPos::getY).orElse(home.origin().y() + FLOORS);
        var spot = barrel(level, home, places, door).or(() -> tidiest(level, home, low, high, lowest, highest));
        spot.ifPresent(to -> {
            level.removeBlock(from, false);
            level.setBlockAndUpdate(to, VillageChestBlocks.block().defaultBlockState());
            village.moveStorehouse(new Position(to.getX(), to.getY(), to.getZ()));
        });
        return spot;
    }

    /** The places the generator marked in the storehouse, if it drew it; none for one built from a template. */
    private static List<GeneratedPlaces.Place> places(ServerLevel level, Village village, Lot home) {
        return level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE).of(village.id()).stream()
                .filter(done -> done.lot().equals(home))
                .findFirst()
                .map(work -> GeneratedPlaces.of(home, work.blueprint(), work.rotation()))
                .orElse(List.of());
    }

    /**
     * The crate of a generated storehouse the chest takes the place of: one still standing where
     * the plan has it, with no lantern on it (a lantern does not stand on a chest), the nearest
     * its door; empty for a storehouse built from a template, or one with no such barrel left.
     */
    private static Optional<BlockPos> barrel(ServerLevel level, Lot home, List<GeneratedPlaces.Place> places,
                                             Optional<BlockPos> door) {
        var lit = places.stream().filter(place -> place.kind() == Anchor.Kind.LIGHT).map(GeneratedPlaces.Place::at).toList();
        var near = door.orElse(new BlockPos(home.origin().x() + home.width() / 2, home.origin().y() + 1,
                home.origin().z() + home.depth() / 2));
        return places.stream()
                .filter(place -> place.kind() == Anchor.Kind.STORAGE)
                .filter(place -> !lit.contains(new Position(place.at().x(), place.at().y() + 1, place.at().z())))
                .map(place -> at(place.at()))
                .filter(level::isLoaded)
                // A crate of today's storehouses; a barrel in one built before crates took their place.
                .filter(pos -> level.getBlockState(pos).is(Blocks.NOTE_BLOCK) || level.getBlockState(pos).is(Blocks.BARREL))
                .min(Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(near)).thenComparing(BlockPos::asLong));
    }

    /** The tidiest free spot inside the walls, from {@code lowest} to {@code highest} up. */
    private static Optional<BlockPos> tidiest(ServerLevel level, Lot home, BlockPos low, BlockPos high, int lowest,
                                              int highest) {
        var middle = new BlockPos(home.origin().x() + home.width() / 2, lowest,
                home.origin().z() + home.depth() / 2);
        return BlockPos.betweenClosedStream(new BlockPos(low.getX() + 1, lowest, low.getZ() + 1),
                        new BlockPos(high.getX() - 1, highest, high.getZ() - 1))
                .map(BlockPos::immutable)
                .filter(pos -> TownHall.tidiness(level, pos).isPresent())
                .min(Comparator.comparingInt((BlockPos pos) -> TownHall.tidiness(level, pos).orElseThrow())
                        .thenComparingDouble(pos -> pos.distSqr(middle)).thenComparing(BlockPos::asLong));
    }

    private static BlockPos at(Position position) {
        return new BlockPos(position.x(), position.y(), position.z());
    }

    /** How many blocks above its ground a storehouse is looked through for a floor. */
    private static final int FLOORS = 3;

    static boolean inside(Lot lot, BlockPos pos) {
        return pos.getX() >= lot.origin().x() && pos.getX() <= lot.maxX()
                && pos.getZ() >= lot.origin().z() && pos.getZ() <= lot.maxZ();
    }
}
