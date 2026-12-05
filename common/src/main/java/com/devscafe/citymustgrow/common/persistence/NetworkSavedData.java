package com.devscafe.citymustgrow.common.persistence;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.colony.ColonyBook;
import com.devscafe.citymustgrow.core.network.Caravan;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.NetworkSnapshot;
import com.devscafe.citymustgrow.core.network.NetworkStore;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.network.WindfallLog;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * {@link NetworkStore} adapter: the village network of a dimension in its own SavedData
 * ({@code data/citymustgrow_network.dat}), next to the villages' file and indexed by their ids.
 * Kept apart so the network can evolve without touching the villages' schema.
 */
public final class NetworkSavedData extends SavedData implements NetworkStore {

    /**
     * 1: initial (network clock, affinities, caravans on the road, planned roads).
     * 2: relations remember the day of their last caravan ({@code last_contact}), roads whether
     *    they were planned blind ({@code blind}); both optional, so format 1 files load as is.
     * 3: the lineages and colonization processes ({@code colonies}); optional, so older files load as is.
     * 4: the caravan windfall memory ({@code windfalls}); optional too.
     */
    public static final int FORMAT = 4;

    private record Relation(VillageId first, VillageId second, int affinity, Optional<Long> lastContact) {
    }

    private record PlannedRoad(VillageId first, VillageId second, List<Integer> points, boolean blind) {
    }

    private static final Codec<Relation> RELATION = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("a").forGetter(Relation::first),
            VillageCodecs.VILLAGE_ID.fieldOf("b").forGetter(Relation::second),
            Codec.INT.fieldOf("affinity").forGetter(Relation::affinity),
            Codec.LONG.lenientOptionalFieldOf("last_contact").forGetter(Relation::lastContact)
    ).apply(instance, Relation::new));

    private static final Codec<Map<ResourceId, Long>> GOODS = Codec.unboundedMap(VillageCodecs.RESOURCE_ID, Codec.LONG);

    private static final Codec<Caravan> CARAVAN = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("from").forGetter(Caravan::from),
            VillageCodecs.VILLAGE_ID.fieldOf("to").forGetter(Caravan::to),
            GOODS.fieldOf("goods").forGetter(Caravan::goods),
            Codec.LONG.fieldOf("departure_day").forGetter(Caravan::departureDay),
            Codec.LONG.fieldOf("arrival_day").forGetter(Caravan::arrivalDay)
    ).apply(instance, Caravan::of));

    /** Waypoints flattened as x0, z0, x1, z1... (a compact int array in NBT). */
    private static final Codec<PlannedRoad> ROAD = RecordCodecBuilder.<PlannedRoad>create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("a").forGetter(PlannedRoad::first),
            VillageCodecs.VILLAGE_ID.fieldOf("b").forGetter(PlannedRoad::second),
            Codec.INT.listOf().fieldOf("points").forGetter(PlannedRoad::points),
            Codec.BOOL.lenientOptionalFieldOf("blind", false).forGetter(PlannedRoad::blind)
    ).apply(instance, PlannedRoad::new)).validate(road -> road.points().size() >= 4 && road.points().size() % 2 == 0
            ? DataResult.success(road) : DataResult.error(() -> "a road needs pairs of coordinates: " + road.points()));

    public static final Codec<NetworkSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            Codec.LONG.fieldOf("next_day").forGetter(data -> data.network.nextDay()),
            LenientCodecs.skipping(RELATION, "relation").fieldOf("relations").forGetter(NetworkSavedData::relations),
            LenientCodecs.skipping(CARAVAN, "caravan").fieldOf("caravans").forGetter(data -> data.network.caravans()),
            LenientCodecs.skipping(ROAD, "planned road").fieldOf("roads").forGetter(NetworkSavedData::roads),
            ColonyCodecs.STATE.optionalFieldOf("colonies", ColonyBook.State.EMPTY)
                    .forGetter(data -> data.network.colonies().state()),
            WindfallCodecs.STATE.optionalFieldOf("windfalls", WindfallLog.State.EMPTY)
                    .forGetter(data -> data.network.windfalls().state())
    ).apply(instance, NetworkSavedData::decode));

    public static final SavedDataType<NetworkSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_network", NetworkSavedData::new, CODEC,
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final VillageNetwork network;

    public NetworkSavedData() {
        this(new VillageNetwork());
    }

    private NetworkSavedData(VillageNetwork network) {
        this.network = network;
    }

    public static NetworkSavedData of(VillageNetwork network) {
        return new NetworkSavedData(network);
    }

    @Override
    public VillageNetwork network() {
        return network;
    }

    @Override
    public void changed() {
        setDirty();
    }

    private static NetworkSavedData decode(int format, long nextDay, List<Relation> relations, List<Caravan> caravans,
                                           List<PlannedRoad> roads, ColonyBook.State colonies,
                                           WindfallLog.State windfalls) {
        var affinity = new TreeMap<Link, Integer>();
        var lastContact = new TreeMap<Link, Long>();
        relations.forEach(relation -> {
            var link = Link.between(relation.first(), relation.second());
            affinity.put(link, relation.affinity());
            relation.lastContact().ifPresent(day -> lastContact.put(link, day));
        });
        var blind = new TreeSet<Link>();
        roads.stream().filter(PlannedRoad::blind).forEach(road -> blind.add(Link.between(road.first(), road.second())));
        var planned = new TreeMap<Link, Road>();
        roads.forEach(road -> planned.put(Link.between(road.first(), road.second()), new Road(IntStream
                .range(0, road.points().size() / 2)
                .mapToObj(i -> new RoadPoint(road.points().get(2 * i), road.points().get(2 * i + 1)))
                .toList())));
        return new NetworkSavedData(VillageNetwork.restore(
                new NetworkSnapshot(nextDay, affinity, caravans, planned, lastContact, blind, colonies, windfalls)));
    }

    private List<Relation> relations() {
        return network.snapshot().affinity().entrySet().stream()
                .map(entry -> new Relation(entry.getKey().first(), entry.getKey().second(), entry.getValue(),
                        network.lastContact(entry.getKey()).isPresent()
                                ? Optional.of(network.lastContact(entry.getKey()).getAsLong()) : Optional.empty()))
                .toList();
    }

    private List<PlannedRoad> roads() {
        return network.roads().entrySet().stream()
                .map(entry -> new PlannedRoad(entry.getKey().first(), entry.getKey().second(), entry.getValue().waypoints()
                        .stream().flatMap(point -> Stream.of(point.x(), point.z())).toList(),
                        network.blindRoads().contains(entry.getKey())))
                .toList();
    }
}
