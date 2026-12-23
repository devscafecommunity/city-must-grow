package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.worldgen.FoundingHallPiece;
import com.devscafe.citymustgrow.common.worldgen.GrownBuildingPiece;
import com.devscafe.citymustgrow.common.worldgen.VillageStructure;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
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

    /**
     * The hall taken: its lot, the blueprint it was built from, how it is turned and where its door
     * faces; and what the village grew into before it was found (formula das vilas, step 3): the
     * buildings it raised and the level it reached (1 for a village born and found as its hall).
     */
    public record Found(Lot lot, ResourceId blueprint, int rotation, Facing front, List<Grown> grown, int level) {

        public Found {
            grown = List.copyOf(grown);
        }

        public Found(Lot lot, ResourceId blueprint, int rotation, Facing front) {
            this(lot, blueprint, rotation, front, List.of(), 1);
        }
    }

    /** A building a generated village raised as it grew: its lot, its blueprint, its turn. */
    public record Grown(Lot lot, ResourceId blueprint, int rotation) {
    }

    private GeneratedHall() {
    }

    /** The hall the world generated round the village's bell, now the village's; empty for any other village. */
    static Optional<Found> adopt(ServerLevel level, Village village) {
        var center = village.site().center();
        var bell = new BlockPos(center.x(), center.y(), center.z());
        return born(level, bell).map(piece -> adopt(level, village, piece, grown(level, bell)));
    }

    /** The buildings the village round the bell at {@code bell} grew before it was found, as its structure recorded them. */
    static List<GrownBuildingPiece> grown(ServerLevel level, BlockPos bell) {
        var start = level.structureManager().getStructureWithPieceAt(bell, StructureTags.VILLAGE);
        if (!start.isValid()) {
            return List.of();
        }
        return start.getPieces().stream().filter(GrownBuildingPiece.class::isInstance).map(GrownBuildingPiece.class::cast).toList();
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
        // The hall stands at the site surveyed near its start chunk, up to a few chunks from the bell's.
        int far = Math.ceilDiv(com.devscafe.citymustgrow.common.worldgen.VillageSites.MOST_OFFSET + 16, 16);
        var here = new ChunkPos(bell);
        var chunks = new java.util.ArrayList<ChunkPos>();
        for (int dx = -far; dx <= far; dx++) {
            for (int dz = -far; dz <= far; dz++) {
                chunks.add(new ChunkPos(here.x + dx, here.z + dz));
            }
        }
        chunks.sort(java.util.Comparator.comparingInt(chunk -> Math.abs(chunk.x - here.x) + Math.abs(chunk.z - here.z)));
        var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(StructureTags.VILLAGE)
                .stream()
                .flatMap(HolderSet::stream)
                .map(Holder::value)
                .filter(VillageStructure.class::isInstance)
                .map(VillageStructure.class::cast)
                .toList();
        return chunks.stream()
                .flatMap(chunk -> structures.stream().flatMap(structure -> structure
                        .plan(level.registryAccess(), level.getSeed(), chunk, generator, randomState, level).stream()))
                .filter(piece -> piece.bell().filter(bell::equals).isPresent())
                .findFirst();
    }

    /** The village takes {@code piece}'s hall as its own: its lot, its bell inside, the warehouse chest beside it. */
    public static Found adopt(ServerLevel level, Village village, FoundingHallPiece piece) {
        return adopt(level, village, piece, List.of());
    }

    /**
     * As {@link #adopt(ServerLevel, Village, FoundingHallPiece)}, and the buildings the village grew
     * ({@code grown}) are its own too, at the level it reached: it knows what they are made of, so it
     * repairs and improves them as ones it raised.
     */
    public static Found adopt(ServerLevel level, Village village, FoundingHallPiece piece, List<GrownBuildingPiece> grown) {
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
        var raised = new java.util.ArrayList<Grown>();
        int reached = 1;
        for (var building : grown) {
            var lot = building.lot();
            if (village.plan().lots().stream().noneMatch(other -> other.overlaps(lot, 0))) {
                village.plan().add(lot);
                raised.add(new Grown(lot, building.recipe(), building.rotation()));
            }
            reached = Math.max(reached, building.villageLevel());
        }
        if (reached > village.level()) {
            village.setLevel(reached);
        }
        return new Found(hall, piece.recipe(), piece.rotation(), piece.front(), raised, reached);
    }
}
