package com.devscafe.citymustgrow.common.network;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The ground each road between villages was first surveyed on ({@code data/citymustgrow_road_ground.dat}
 * per dimension), column by column: the land's height and whether it was land or water. A road is
 * dressed again on the ground it was laid on, not on itself: once a bridge stands over a river, its
 * deck and piers are no water to look at, and a road's half steps no land.
 */
public final class RoadSurveySavedData extends SavedData {

    /** 1: each road's columns as x, z, y and the ground's ordinal, four numbers a column. */
    public static final int FORMAT = 1;

    private record Surveyed(VillageId first, VillageId second, List<Integer> cells) {

        static final Codec<Surveyed> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.xmap(VillageId::new, VillageId::value).fieldOf("first").forGetter(Surveyed::first),
                UUIDUtil.STRING_CODEC.xmap(VillageId::new, VillageId::value).fieldOf("second").forGetter(Surveyed::second),
                Codec.INT.listOf().fieldOf("cells").forGetter(Surveyed::cells)
        ).apply(instance, Surveyed::new));
    }

    public static final Codec<RoadSurveySavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            Surveyed.CODEC.listOf().fieldOf("roads").forGetter(RoadSurveySavedData::saved)
    ).apply(instance, (format, roads) -> new RoadSurveySavedData(roads)));

    public static final SavedDataType<RoadSurveySavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_road_ground", RoadSurveySavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<Link, TreeMap<RoadPoint, RoadGround.Cell>> roads = new TreeMap<>();

    public RoadSurveySavedData() {
    }

    private RoadSurveySavedData(List<Surveyed> saved) {
        for (var road : saved) {
            var cells = road.cells();
            var link = Link.between(road.first(), road.second());
            for (int i = 0; i + 3 < cells.size(); i += 4) {
                int ground = cells.get(i + 3);
                if (ground >= 0 && ground < RoadGround.Ground.values().length) {
                    of(link).put(new RoadPoint(cells.get(i), cells.get(i + 1)),
                            new RoadGround.Cell(cells.get(i + 2), RoadGround.Ground.values()[ground]));
                }
            }
        }
    }

    public static RoadSurveySavedData of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    private List<Surveyed> saved() {
        var saved = new ArrayList<Surveyed>();
        roads.forEach((link, cells) -> {
            var flat = new ArrayList<Integer>(cells.size() * 4);
            cells.forEach((point, cell) -> {
                flat.add(point.x());
                flat.add(point.z());
                flat.add(cell.y());
                flat.add(cell.ground().ordinal());
            });
            saved.add(new Surveyed(link.first(), link.second(), flat));
        });
        return saved;
    }

    private TreeMap<RoadPoint, RoadGround.Cell> of(Link link) {
        return roads.computeIfAbsent(link, fresh -> new TreeMap<>(java.util.Comparator.comparingInt(RoadPoint::x)
                .thenComparingInt(RoadPoint::z)));
    }

    /** The ground of the road's column as first surveyed, if it was. */
    public Optional<RoadGround.Cell> cell(Link link, RoadPoint point) {
        var cells = roads.get(link);
        return cells == null ? Optional.empty() : Optional.ofNullable(cells.get(point));
    }

    /** Remembers a column of the road's ground, unless it was known already. */
    public void remember(Link link, RoadPoint point, RoadGround.Cell cell) {
        if (of(link).putIfAbsent(point, cell) == null) {
            setDirty();
        }
    }
}
