package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The wall columns each village's cartographer built ({@code data/citymustgrow_walls.dat} per
 * dimension): when the village grows past its wall, the columns left inside are taken down (and
 * their material goes back to the stock), never a player's own fences. Also the towers and
 * gatehouses it started across its wall ({@link Piece}): paid for when started, raised block by
 * block, and taken down when the wall no longer runs through them.
 */
public final class WallsSavedData extends SavedData {

    /** 1: the built wall columns (the bottom block of each) per village; the pieces started (none in older saves). */
    public static final int FORMAT = 1;

    /**
     * A tower or a gatehouse the village started across its wall: the generator's recipe (its
     * blueprint's id), the column of the wall's line at its middle, its quarter turns and its floor
     * ({@link com.devscafe.citymustgrow.core.app.WallPiece}).
     */
    public record Piece(ResourceId recipe, Position center, int rotation, int floor) {

        static final Codec<Piece> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                VillageCodecs.RESOURCE_ID.fieldOf("recipe").forGetter(Piece::recipe),
                VillageCodecs.POSITION.fieldOf("center").forGetter(Piece::center),
                Codec.INT.fieldOf("rotation").forGetter(Piece::rotation),
                Codec.INT.fieldOf("floor").forGetter(Piece::floor)
        ).apply(instance, Piece::new));
    }

    private record Started(VillageId village, List<Piece> pieces) {

        static final Codec<Started> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.xmap(VillageId::new, VillageId::value).fieldOf("village").forGetter(Started::village),
                Piece.CODEC.listOf().fieldOf("pieces").forGetter(Started::pieces)
        ).apply(instance, Started::new));
    }

    private record Built(VillageId village, List<Position> columns) {

        static final Codec<Built> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.xmap(VillageId::new, VillageId::value).fieldOf("village").forGetter(Built::village),
                VillageCodecs.POSITION.listOf().fieldOf("columns").forGetter(Built::columns)
        ).apply(instance, Built::new));
    }

    public static final Codec<WallsSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            Built.CODEC.listOf().fieldOf("walls").forGetter(data -> data.walls.entrySet().stream()
                    .map(entry -> new Built(entry.getKey(), entry.getValue())).toList()),
            Started.CODEC.listOf().optionalFieldOf("pieces", List.of()).forGetter(data -> data.pieces.entrySet().stream()
                    .map(entry -> new Started(entry.getKey(), entry.getValue())).toList())
    ).apply(instance, (format, walls, pieces) -> new WallsSavedData(walls, pieces)));

    public static final SavedDataType<WallsSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_walls", WallsSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<VillageId, List<Position>> walls = new TreeMap<>();
    private final TreeMap<VillageId, List<Piece>> pieces = new TreeMap<>();

    public WallsSavedData() {
    }

    private WallsSavedData(List<Built> walls, List<Started> pieces) {
        walls.forEach(built -> this.walls.put(built.village(), List.copyOf(built.columns())));
        pieces.forEach(started -> this.pieces.put(started.village(), List.copyOf(started.pieces())));
    }

    /** The towers and gatehouses the village started, in the order it started them. */
    public List<Piece> pieces(VillageId village) {
        return pieces.getOrDefault(village, List.of());
    }

    public void addPiece(VillageId village, Piece piece) {
        var started = pieces(village);
        if (!started.contains(piece)) {
            pieces.put(village, Stream.concat(started.stream(), Stream.of(piece)).toList());
            setDirty();
        }
    }

    public void removePiece(VillageId village, Piece piece) {
        var started = pieces(village);
        if (started.contains(piece)) {
            pieces.put(village, started.stream().filter(other -> !other.equals(piece)).toList());
            setDirty();
        }
    }

    public List<Position> columns(VillageId village) {
        return walls.getOrDefault(village, List.of());
    }

    public void add(VillageId village, Position column) {
        var columns = columns(village);
        if (!columns.contains(column)) {
            walls.put(village, Stream.concat(columns.stream(), Stream.of(column)).toList());
            setDirty();
        }
    }

    public void remove(VillageId village, Position column) {
        var columns = columns(village);
        if (columns.contains(column)) {
            walls.put(village, columns.stream().filter(other -> !other.equals(column)).toList());
            setDirty();
        }
    }
}
