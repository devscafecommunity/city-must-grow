package com.devscafe.citymustgrow.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.network.Caravan;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.NetworkSnapshot;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Map;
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
