package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.worldgen.FoundingHallPiece;
import com.devscafe.citymustgrow.common.worldgen.VillageStructure;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;

/**
 * A village the world generated was born with its town hall (decision geracao-de-vilas): the
 * village takes the hall standing round its bell as its own at once, with the blueprint it was
 * built from (so it repairs and improves it like one it raised), instead of setting a plot aside
 * and building a new one. The bell moves inside if it hangs in the hall's belfry (the belfry keeps
 * its own), and the warehouse chest goes beside it.
 */
public final class GeneratedHall {

    /** The hall taken: its lot, the blueprint it was built from, how it is turned and where its door faces. */
    public record Found(Lot lot, ResourceId blueprint, int rotation, Facing front) {
    }

    private GeneratedHall() {
    }

    /** The hall the world generated round the village's bell, now the village's; empty for any other village. */
    static Optional<Found> adopt(ServerLevel level, Village village) {
        var center = village.site().center();
        var bell = new BlockPos(center.x(), center.y(), center.z());
        return born(level, bell).map(piece -> adopt(level, village, piece));
    }

    /**
     * The founding hall whose bell hangs at {@code bell}: the one the chunk recorded when it was
     * generated or, if it holds no record (a village placed by command), the one any of the game's
     * villages would have stood as there, its bell at that very block.
     */
    static Optional<FoundingHallPiece> born(ServerLevel level, BlockPos bell) {
        var start = level.structureManager().getStructureWithPieceAt(bell, StructureTags.VILLAGE);
        if (start.isValid()) {
            var recorded = start.getPieces().stream()
                    .filter(FoundingHallPiece.class::isInstance)
                    .map(FoundingHallPiece.class::cast)
                    .findFirst();
            if (recorded.isPresent()) {
                return recorded;
            }
        }
        var generator = level.getChunkSource().getGenerator();
        var randomState = level.getChunkSource().randomState();
        var chunk = new ChunkPos(bell);
        return level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(StructureTags.VILLAGE)
                .stream()
                .flatMap(HolderSet::stream)
                .map(Holder::value)
                .filter(VillageStructure.class::isInstance)
                .map(VillageStructure.class::cast)
                .flatMap(structure -> structure.plan(level.getSeed(), chunk, generator, randomState, level).stream())
                .filter(piece -> piece.bell().filter(bell::equals).isPresent())
                .findFirst();
    }

    /** The village takes {@code piece}'s hall as its own: its lot, its bell inside, the warehouse chest beside it. */
    public static Found adopt(ServerLevel level, Village village, FoundingHallPiece piece) {
        var center = village.site().center();
        var bell = new BlockPos(center.x(), center.y(), center.z());
        var hall = piece.lot();
        Plots.plotFor(village.plan(), TownHall.ID).ifPresent(village.plan()::remove);
        village.plan().add(hall);
        if (center.y() == hall.origin().y() + 1) {
            TownHall.moveChestBeside(level, village, hall, bell);
        } else {
            TownHall.moveBellInto(level, village, hall);
        }
        return new Found(hall, piece.recipe(), piece.rotation(), piece.front());
    }
}
