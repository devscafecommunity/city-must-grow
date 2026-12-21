package com.devscafe.citymustgrow.common.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.order.Account;
import com.devscafe.citymustgrow.core.order.MaterialOrder;
import com.devscafe.citymustgrow.core.order.OrderBook;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class OrdersSavedDataTest {

    private static final VillageId VALE = new VillageId(new UUID(0, 1));
    private static final VillageId HAMLET = new VillageId(new UUID(0, 2));

    @Test
    void orders_and_accounts_survive_an_nbt_round_trip() {
        var order = new MaterialOrder(VALE, new TreeMap<>(Map.of(ResourceId.parse("cobblestone"), 76L, ResourceId.parse("coal"), 3L)),
                17, 12, 14);
        var watches = new TreeMap<MaterialKey, Account.Watch>(Map.of(MaterialKey.parse("#minecraft:logs"), new Account.Watch(9, 40),
                MaterialKey.parse("minecraft:coal"), new Account.Watch(10, 3)));
        var accounts = new TreeMap<VillageId, Account>(Map.of(VALE, new Account(watches, 10, 79, 17, 12), HAMLET, Account.NEW));
        var book = OrderBook.restore(new OrderBook.State(List.of(order), accounts));

        Tag tag = OrdersSavedData.CODEC.encodeStart(NbtOps.INSTANCE, new OrdersSavedData(book)).getOrThrow();
        var restored = OrdersSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(restored.book().snapshot()).isEqualTo(book.snapshot());
    }

    @Test
    void a_new_world_has_no_orders() {
        var data = new OrdersSavedData();
        Tag tag = OrdersSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();

        assertThat(OrdersSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow().book().snapshot())
                .isEqualTo(new OrderBook().snapshot());
    }
}
