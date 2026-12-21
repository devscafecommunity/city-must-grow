package com.devscafe.citymustgrow.common.cartography;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.cartography.Orders;
import com.devscafe.citymustgrow.core.cartography.Pin;
import com.devscafe.citymustgrow.core.cartography.Road;
import com.devscafe.citymustgrow.core.cartography.Zone;
import com.devscafe.citymustgrow.core.cartography.ZoneKind;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

class HandOrdersSavedDataTest {

    private static final VillageId VILLAGE = new VillageId(new UUID(3, 4));

    private static Orders full() {
        return new Orders(List.of(new Zone(ZoneKind.KEEP_CLEAR, 1, 2, 10, 12), new Zone(ZoneKind.FARMLAND, 20, 20, 30, 40)),
                Optional.of(new Pin(ResourceId.parse("citymustgrow:forge"), Optional.of(new Position(5, 64, 6)),
                        Optional.of(new Position(7, 65, 8)))),
                List.of(ResourceId.parse("citymustgrow:food"), ResourceId.parse("citymustgrow:shelter")),
                List.of(new Position(1, 64, 1)), List.of(new Road(new Position(0, 64, 0), new Position(30, 64, 5), 12)));
    }

    @Test
    void a_village_s_orders_survive_a_save_and_a_load() {
        var data = new HandOrdersSavedData();
        data.put(VILLAGE, full());

        var tag = HandOrdersSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var loaded = HandOrdersSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.of(VILLAGE)).isEqualTo(full());
        assertThat(loaded.villages()).containsExactly(VILLAGE);
    }

    @Test
    void a_village_with_no_orders_keeps_no_entry_and_nothing_changed_dirties_nothing() {
        var data = new HandOrdersSavedData();
        assertThat(data.of(VILLAGE)).isEqualTo(Orders.NONE);
        data.put(VILLAGE, Orders.NONE);
        assertThat(data.isDirty()).isFalse();

        data.put(VILLAGE, full());
        assertThat(data.isDirty()).isTrue();
        data.setDirty(false);
        data.put(VILLAGE, full());
        assertThat(data.isDirty()).isFalse();

        data.put(VILLAGE, Orders.NONE);
        assertThat(data.isDirty()).isTrue();
        assertThat(data.villages()).isEmpty();
    }

    @Test
    void a_spoilt_zone_or_road_is_skipped_and_the_rest_kept() {
        var data = new HandOrdersSavedData();
        data.put(VILLAGE, full());
        var tag = (net.minecraft.nbt.CompoundTag) HandOrdersSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var orders = tag.getListOrEmpty("villages").getCompoundOrEmpty(0).getCompoundOrEmpty("orders");
        orders.getListOrEmpty("zones").getCompoundOrEmpty(0).putString("kind", "lava_lake");

        var loaded = HandOrdersSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.of(VILLAGE).zones()).containsExactly(new Zone(ZoneKind.FARMLAND, 20, 20, 30, 40));
        assertThat(loaded.of(VILLAGE).roads()).hasSize(1);
    }
}
