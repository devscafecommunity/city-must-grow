package com.devscafe.citymustgrow.common.order;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.order.Account;
import com.devscafe.citymustgrow.core.order.MaterialOrder;
import com.devscafe.citymustgrow.core.order.OrderBook;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The material orders of a dimension ({@code data/citymustgrow_orders.dat}; decision
 * village-progression §15): the orders on the road and each village's account with the merchants.
 */
public final class OrdersSavedData extends SavedData {

    /** 1: orders and accounts. */
    public static final int FORMAT = 1;

    private record SavedWatch(String key, long since, long missing) {

        static final Codec<SavedWatch> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("key").forGetter(SavedWatch::key),
                Codec.LONG.fieldOf("since").forGetter(SavedWatch::since),
                Codec.LONG.fieldOf("missing").forGetter(SavedWatch::missing)
        ).apply(instance, SavedWatch::new));
    }

    private record SavedAccount(VillageId village, List<SavedWatch> watches, long weekStart, long weekUnits,
                                long weekEmeralds, long lastDay) {

        static final Codec<SavedAccount> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(SavedAccount::village),
                SavedWatch.CODEC.listOf().fieldOf("watches").forGetter(SavedAccount::watches),
                Codec.LONG.fieldOf("week_start").forGetter(SavedAccount::weekStart),
                Codec.LONG.fieldOf("week_units").forGetter(SavedAccount::weekUnits),
                Codec.LONG.fieldOf("week_emeralds").forGetter(SavedAccount::weekEmeralds),
                Codec.LONG.fieldOf("last_day").forGetter(SavedAccount::lastDay)
        ).apply(instance, SavedAccount::new));

        static SavedAccount of(VillageId village, Account account) {
            var watches = account.watches().entrySet().stream()
                    .map(watch -> new SavedWatch(watch.getKey().toString(), watch.getValue().sinceDay(),
                            watch.getValue().missingThen()))
                    .toList();
            return new SavedAccount(village, watches, account.weekStart(), account.weekUnits(), account.weekEmeralds(),
                    account.lastDay());
        }

        Account account() {
            var restored = new TreeMap<MaterialKey, Account.Watch>();
            watches.forEach(watch -> restored.put(MaterialKey.parse(watch.key()), new Account.Watch(watch.since(), watch.missing())));
            return new Account(restored, weekStart, weekUnits, weekEmeralds, lastDay);
        }
    }

    private static final Codec<Map<ResourceId, Long>> GOODS = Codec.unboundedMap(VillageCodecs.RESOURCE_ID, Codec.LONG);

    static final Codec<MaterialOrder> ORDER = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(MaterialOrder::village),
            GOODS.fieldOf("goods").forGetter(MaterialOrder::goods),
            Codec.LONG.fieldOf("emeralds").forGetter(MaterialOrder::emeralds),
            Codec.LONG.fieldOf("placed_day").forGetter(MaterialOrder::placedDay),
            Codec.LONG.fieldOf("arrival_day").forGetter(MaterialOrder::arrivalDay)
    ).apply(instance, (village, goods, emeralds, placed, arrival) -> new MaterialOrder(village, new TreeMap<>(goods), emeralds,
            placed, arrival)));

    public static final Codec<OrdersSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(ORDER, "material order").fieldOf("orders").forGetter(data -> data.book.orders()),
            LenientCodecs.skipping(SavedAccount.CODEC, "order account").fieldOf("accounts").forGetter(OrdersSavedData::accounts)
    ).apply(instance, (format, orders, accounts) -> {
        var byVillage = new TreeMap<VillageId, Account>();
        accounts.forEach(saved -> byVillage.put(saved.village(), saved.account()));
        return new OrdersSavedData(OrderBook.restore(new OrderBook.State(orders, byVillage)));
    }));

    public static final SavedDataType<OrdersSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_orders", OrdersSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final OrderBook book;

    public OrdersSavedData() {
        this(new OrderBook());
    }

    OrdersSavedData(OrderBook book) {
        this.book = book;
    }

    public OrderBook book() {
        return book;
    }

    private List<SavedAccount> accounts() {
        return book.snapshot().accounts().entrySet().stream()
                .map(entry -> SavedAccount.of(entry.getKey(), entry.getValue()))
                .toList();
    }
}
