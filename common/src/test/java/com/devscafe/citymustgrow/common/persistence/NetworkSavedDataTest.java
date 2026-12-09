package com.devscafe.citymustgrow.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.colony.ColonyBook;
import com.devscafe.citymustgrow.core.colony.Expedition;
import com.devscafe.citymustgrow.core.colony.Settled;
import com.devscafe.citymustgrow.core.network.Caravan;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.NetworkSnapshot;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class NetworkSavedDataTest {

    private static final VillageId A = new VillageId(new UUID(0, 1));
    private static final VillageId B = new VillageId(new UUID(0, 2));
    private static final VillageId C = new VillageId(new UUID(0, 3));

    @Test
    void survives_an_nbt_round_trip_with_identical_state() {
        var data = new NetworkSavedData();
        var network = data.network();
        network.startAt(12);
        network.restoreAffinity(Link.between(B, A), 7);
        network.restoreAffinity(Link.between(A, C), 1);
        network.addRoad(Link.between(A, B), new Road(List.of(new RoadPoint(0, 0), new RoadPoint(40, -8), new RoadPoint(90, -8))));

        var restored = roundTrip(data);

        assertThat(restored.network().snapshot()).isEqualTo(data.network().snapshot());
    }

    @Test
    void caravans_on_the_road_are_kept_with_their_goods_and_dates() {
        var data = roundTrip(withCaravan());

        assertThat(data.network().caravans()).singleElement().isEqualTo(Caravan.of(A, B,
                Map.of(ResourceId.parse("bread"), 15L, ResourceId.parse("oak_log"), 20L), 3, 5));
    }

    @Test
    void lineages_searches_and_contacts_survive_a_round_trip() {
        var data = new NetworkSavedData();
        var colonies = data.network().colonies();
        colonies.enroll(A);
        colonies.adopt(B, A);
        colonies.adopt(C, B);
        colonies.contact(A);
        colonies.put(A, ColonyBook.Process.started(4).tried(Optional.of(
                new ColonyBook.Site(new Position(10, 64, -20), Landscape.TAIGA, 77))).finished());
        colonies.put(B, ColonyBook.Process.started(9).tried(Optional.empty()));
        colonies.end(C, 12);
        colonies.launch(new Expedition(B, new ColonyBook.Site(new Position(300, 70, 20), Landscape.PLAINS, 81), 5, 2,
                new java.util.TreeMap<>(Map.of(ResourceId.parse("bread"), 30L, ResourceId.parse("oak_log"), 32L)), 6, 8));
        colonies.settle(new Settled(C, B, java.util.OptionalLong.of(11)));
        colonies.settle(new Settled(B, A, java.util.OptionalLong.empty()));
        colonies.reject(A, new Position(-50, 64, 90));
        colonies.reject(A, new Position(70, 64, 90));
        colonies.founding(A, 13);
        colonies.supportUntil(C, 20);
        colonies.crown(B);

        var restored = roundTrip(data);

        assertThat(restored.network().colonies().state()).isEqualTo(colonies.state());
        assertThat(restored.network().colonies().lineage(C).orElseThrow().letter()).isEqualTo("C");
        assertThat(restored.network().colonies().capitalOf(C)).contains(B);
    }

    @Test
    void the_windfall_memory_survives_a_round_trip_and_older_files_load_without_it() {
        var data = new NetworkSavedData();
        var table = new com.devscafe.citymustgrow.core.network.Windfalls(
                java.util.List.of(new com.devscafe.citymustgrow.core.network.Windfalls.Entry(ResourceId.parse("diamond"), 1, 1, 1)),
                1000, 0, 1, 0, 0, 0, 5, 5, 100);
        var log = data.network().windfalls();
        log.since(new com.devscafe.citymustgrow.core.network.WindfallLog.Leg(Link.between(A, B), true), 4);
        log.since(new com.devscafe.citymustgrow.core.network.WindfallLog.Leg(Link.between(A, B), false), 9);
        assertThat(table.entries()).isNotEmpty();

        var restored = roundTrip(data);

        assertThat(restored.network().windfalls().state()).isEqualTo(log.state());
        Tag old = NetworkSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var compound = old.asCompound().orElseThrow().copy();
        compound.remove("windfalls");
        assertThat(NetworkSavedData.CODEC.parse(NbtOps.INSTANCE, compound).getOrThrow().network().windfalls().state())
                .isEqualTo(com.devscafe.citymustgrow.core.network.WindfallLog.State.EMPTY);
    }

    @Test
    void a_file_from_before_colonization_loads_with_none() {
        Tag old = NetworkSavedData.CODEC.encodeStart(NbtOps.INSTANCE, new NetworkSavedData()).getOrThrow();
        var compound = old.asCompound().orElseThrow().copy();
        compound.remove("colonies");

        var data = NetworkSavedData.CODEC.parse(NbtOps.INSTANCE, compound).getOrThrow();

        assertThat(data.network().colonies().state()).isEqualTo(ColonyBook.State.EMPTY);
    }

    @Test
    void a_bad_lineage_is_kept_aside_and_the_rest_loads() {
        var data = new NetworkSavedData();
        data.network().colonies().enroll(A);
        var tag = NetworkSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow().asCompound().orElseThrow().copy();
        var lineages = tag.getCompoundOrEmpty("colonies").getListOrEmpty("lineages");
        var broken = new net.minecraft.nbt.CompoundTag();
        broken.putString("village", "not a uuid");
        lineages.add(broken);

        var loaded = NetworkSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.network().colonies().state().lineages()).containsOnlyKeys(A);
    }

    @Test
    void a_network_that_never_started_stays_unstarted() {
        assertThat(roundTrip(new NetworkSavedData()).network().started()).isFalse();
    }

    @Test
    void changes_mark_the_data_dirty() {
        var data = new NetworkSavedData();
        assertThat(data.isDirty()).isFalse();

        data.changed();

        assertThat(data.isDirty()).isTrue();
    }

    @Test
    void stores_the_schema_format_version() {
        Tag tag = NetworkSavedData.CODEC.encodeStart(NbtOps.INSTANCE, new NetworkSavedData()).getOrThrow();

        assertThat(tag.asCompound().orElseThrow().getIntOr("format", -1)).isEqualTo(NetworkSavedData.FORMAT);
    }

    private static NetworkSavedData withCaravan() {
        return NetworkSavedData.of(VillageNetwork.restore(new NetworkSnapshot(3, new TreeMap<>(),
                List.of(Caravan.of(A, B, Map.of(ResourceId.parse("bread"), 15L, ResourceId.parse("oak_log"), 20L), 3, 5)),
                new TreeMap<>())));
    }

    private static NetworkSavedData roundTrip(NetworkSavedData data) {
        Tag tag = NetworkSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return NetworkSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }
}
