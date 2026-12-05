package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.HallCandidates;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;

/**
 * A village the world generated already has houses: one of them near the bell becomes its town
 * hall at once, instead of the village saving for a new one it cannot afford (second playtest: the
 * hall was never built, and a fine house stood right by the bell). Only a big family house of its
 * biome may ({@link HallCandidates}): never a workshop (third playtest: the bell went into the
 * blacksmith's). The house is read from the village's structure pieces; its footprint becomes the
 * hall's lot, any plot set aside for a hall is given back, and the bell (and the warehouse chest)
 * move in. A village with no such house builds its own hall.
 */
final class NaturalTownHall {

    /** Houses this far from the bell may become the hall. */
    private static final int REACH = 32;

    private record House(Lot lot, int rank) {
    }

    private NaturalTownHall() {
    }

    /** The village's own house that became its town hall, if it is a generated village with a fitting one. */
    static Optional<Lot> adopt(ServerLevel level, Village village) {
        var plot = Plots.plotFor(village.plan(), TownHall.ID);
        return best(level, village, other -> plot.filter(other::equals).isEmpty())
                .map(hall -> {
                    plot.ifPresent(village.plan()::remove);
                    village.plan().add(hall);
                    TownHall.moveBellInto(level, village, hall);
                    return hall;
                });
    }

    /**
     * A hall adopted before the list of fitting houses (a workshop, say) is swapped for the best
     * fitting house, the bell and chest moving with it. Empty if the hall is fine (or was built).
     */
    static Optional<Lot> reconsider(ServerLevel level, Village village) {
        var current = TownHall.built(village);
        if (current.isEmpty()) {
            return Optional.empty();
        }
        var hall = current.get();
        boolean generated = pieces(level, village)
                .anyMatch(piece -> lot(piece.getBoundingBox()).equals(hall));
        boolean fitting = houses(level, village).anyMatch(house -> house.lot().equals(hall));
        if (!generated || fitting) {
            return Optional.empty();
        }
        return best(level, village, other -> !other.equals(hall)).map(better -> {
            village.plan().remove(hall);
            village.plan().add(better);
            TownHall.moveBellInto(level, village, better);
            return better;
        });
    }

    private static Optional<Lot> best(ServerLevel level, Village village, Predicate<Lot> counts) {
        var center = village.site().center();
        return houses(level, village)
                .filter(house -> house.lot().distanceSquaredTo(center) <= (long) REACH * REACH)
                .filter(house -> village.plan().lots().stream().filter(counts)
                        .noneMatch(other -> other.overlaps(house.lot(), 0)))
                .min(Comparator.comparingInt(House::rank)
                        .thenComparingLong(house -> house.lot().distanceSquaredTo(center)))
                .map(House::lot);
    }

    private static Stream<House> houses(ServerLevel level, Village village) {
        return pieces(level, village)
                .flatMap(piece -> piece.getElement() instanceof SinglePoolElement single
                        ? Stream.of(Map.entry(piece, HallCandidates.rank(single.getTemplateLocation().getPath())))
                        : Stream.empty())
                .filter(entry -> entry.getValue().isPresent())
                .map(entry -> new House(lot(entry.getKey().getBoundingBox()), entry.getValue().getAsInt()));
    }

    private static Stream<PoolElementStructurePiece> pieces(ServerLevel level, Village village) {
        var center = village.site().center();
        var bell = new BlockPos(center.x(), center.y(), center.z());
        var start = level.structureManager().getStructureWithPieceAt(bell, StructureTags.VILLAGE);
        if (!start.isValid()) {
            return Stream.empty();
        }
        return start.getPieces().stream()
                .filter(PoolElementStructurePiece.class::isInstance)
                .map(PoolElementStructurePiece.class::cast);
    }

    private static Lot lot(BoundingBox box) {
        return new Lot(TownHall.ID, SettlementScanner.position(new BlockPos(box.minX(), box.minY(), box.minZ())),
                box.getXSpan(), box.getZSpan());
    }
}
