package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;

/**
 * A village the world generated already has houses: the biggest one near the bell becomes its
 * town hall at once, instead of the village saving for a new one it cannot afford (second
 * playtest: the hall was never built, and a fine house stood right by the bell). The house is read
 * from the village's structure pieces (vanilla jigsaw houses: no farms, pens or stables); its
 * footprint becomes the hall's lot, any plot set aside for a hall is given back, and the bell
 * moves in.
 */
final class NaturalTownHall {

    /** Houses this far from the bell may become the hall. */
    private static final int REACH = 32;
    /** Smaller houses are no hall: a hut is not where the village meets. */
    private static final int MIN_AREA = 30;

    private NaturalTownHall() {
    }

    /** The village's own house that became its town hall, if it is a generated village with one big enough. */
    static Optional<Lot> adopt(ServerLevel level, Village village) {
        var center = village.site().center();
        var bell = new BlockPos(center.x(), center.y(), center.z());
        var start = level.structureManager().getStructureWithPieceAt(bell, StructureTags.VILLAGE);
        if (!start.isValid()) {
            return Optional.empty();
        }
        var plot = Plots.plotFor(village.plan(), TownHall.ID);
        return start.getPieces().stream()
                .filter(PoolElementStructurePiece.class::isInstance)
                .map(PoolElementStructurePiece.class::cast)
                .filter(NaturalTownHall::isHouse)
                .map(PoolElementStructurePiece::getBoundingBox)
                .filter(box -> box.getXSpan() * box.getZSpan() >= MIN_AREA)
                .map(NaturalTownHall::lot)
                .filter(lot -> lot.distanceSquaredTo(center) <= (long) REACH * REACH)
                .filter(lot -> village.plan().lots().stream()
                        .filter(other -> plot.filter(other::equals).isEmpty())
                        .noneMatch(other -> other.overlaps(lot, 0)))
                .max(Comparator.comparingInt((Lot lot) -> lot.width() * lot.depth())
                        .thenComparingLong(lot -> -lot.distanceSquaredTo(center)))
                .map(hall -> {
                    plot.ifPresent(village.plan()::remove);
                    village.plan().add(hall);
                    TownHall.moveBellInto(level, village, hall);
                    return hall;
                });
    }

    private static boolean isHouse(PoolElementStructurePiece piece) {
        if (!(piece.getElement() instanceof SinglePoolElement single)) {
            return false;
        }
        String path = single.getTemplateLocation().getPath();
        return path.contains("/houses/") && !path.contains("farm") && !path.contains("pen")
                && !path.contains("stable") && !path.contains("_animal");
    }

    private static Lot lot(BoundingBox box) {
        return new Lot(TownHall.ID, SettlementScanner.position(new BlockPos(box.minX(), box.minY(), box.minZ())),
                box.getXSpan(), box.getZSpan());
    }
}
