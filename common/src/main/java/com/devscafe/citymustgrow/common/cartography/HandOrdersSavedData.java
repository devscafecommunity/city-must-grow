package com.devscafe.citymustgrow.common.cartography;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.cartography.OrderBook;
import com.devscafe.citymustgrow.core.cartography.Orders;
import com.devscafe.citymustgrow.core.cartography.Pin;
import com.devscafe.citymustgrow.core.cartography.Road;
import com.devscafe.citymustgrow.core.cartography.Zone;
import com.devscafe.citymustgrow.core.cartography.ZoneKind;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Each village's orders given with the Cartographer's Hand ({@code data/citymustgrow_hand_orders.dat}
 * per dimension; decision mao-do-cartografo). A village with no orders keeps no entry.
 */
public final class HandOrdersSavedData extends SavedData implements OrderBook {

    /** 1: zones, pin, the needs' order, demolitions and roads per village. */
    public static final int FORMAT = 1;

    /** A zone's kind by its name; an unknown one is an error the lenient list skips, never a crash on load. */
    static final Codec<ZoneKind> ZONE_KIND = Codec.STRING.comapFlatMap(
            name -> java.util.Arrays.stream(ZoneKind.values()).filter(kind -> kind.name().equalsIgnoreCase(name)).findFirst()
                    .map(com.mojang.serialization.DataResult::success)
                    .orElseGet(() -> com.mojang.serialization.DataResult.error(() -> "no zone kind " + name)),
            kind -> kind.name().toLowerCase(Locale.ROOT));

    static final Codec<Zone> ZONE = RecordCodecBuilder.create(instance -> instance.group(
            ZONE_KIND.fieldOf("kind").forGetter(Zone::kind),
            Codec.INT.fieldOf("min_x").forGetter(Zone::minX),
            Codec.INT.fieldOf("min_z").forGetter(Zone::minZ),
            Codec.INT.fieldOf("max_x").forGetter(Zone::maxX),
            Codec.INT.fieldOf("max_z").forGetter(Zone::maxZ)
    ).apply(instance, Zone::between));

    static final Codec<Pin> PIN = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.RESOURCE_ID.fieldOf("building").forGetter(Pin::building),
            VillageCodecs.POSITION.optionalFieldOf("spot").forGetter(Pin::spot),
            VillageCodecs.POSITION.optionalFieldOf("lot").forGetter(Pin::lot)
    ).apply(instance, Pin::new));

    static final Codec<Road> ROAD = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.POSITION.fieldOf("from").forGetter(Road::from),
            VillageCodecs.POSITION.fieldOf("to").forGetter(Road::to),
            Codec.INT.fieldOf("laid").forGetter(Road::laid)
    ).apply(instance, Road::new));

    static final Codec<Orders> ORDERS = RecordCodecBuilder.create(instance -> instance.group(
            LenientCodecs.skipping(ZONE, "zone").fieldOf("zones").forGetter(Orders::zones),
            PIN.optionalFieldOf("pin").forGetter(Orders::pin),
            VillageCodecs.RESOURCE_ID.listOf().fieldOf("first").forGetter(Orders::first),
            VillageCodecs.POSITION.listOf().fieldOf("demolitions").forGetter(Orders::demolitions),
            LenientCodecs.skipping(ROAD, "road").fieldOf("roads").forGetter(Orders::roads)
    ).apply(instance, Orders::new));

    /** One village's orders. */
    record Entry(VillageId village, Orders orders) {

        static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Entry::village),
                ORDERS.fieldOf("orders").forGetter(Entry::orders)
        ).apply(instance, Entry::new));
    }

    public static final Codec<HandOrdersSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(Entry.CODEC, "village's orders").fieldOf("villages").forGetter(HandOrdersSavedData::entries)
    ).apply(instance, (format, entries) -> new HandOrdersSavedData(entries)));

    public static final SavedDataType<HandOrdersSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_hand_orders", HandOrdersSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<UUID, Orders> orders = new TreeMap<>();

    public HandOrdersSavedData() {
    }

    private HandOrdersSavedData(List<Entry> saved) {
        saved.forEach(entry -> orders.put(entry.village().value(), entry.orders()));
    }

    @Override
    public Orders of(VillageId village) {
        return orders.getOrDefault(village.value(), Orders.NONE);
    }

    @Override
    public void put(VillageId village, Orders given) {
        var before = given.isEmpty() ? orders.remove(village.value()) : orders.put(village.value(), given);
        if (!given.equals(before == null ? Orders.NONE : before)) {
            setDirty();
        }
    }

    /** The villages with orders. */
    public List<VillageId> villages() {
        return orders.keySet().stream().map(VillageId::new).toList();
    }

    private List<Entry> entries() {
        return orders.entrySet().stream().map(entry -> new Entry(new VillageId(entry.getKey()), entry.getValue())).toList();
    }
}
