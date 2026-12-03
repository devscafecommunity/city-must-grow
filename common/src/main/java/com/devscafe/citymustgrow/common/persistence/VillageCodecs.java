package com.devscafe.citymustgrow.common.persistence;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSnapshot;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import net.minecraft.core.UUIDUtil;

/** Vanilla {@link Codec}s for the core's value types: the bridge between domain and NBT. */
public final class VillageCodecs {

    public static final Codec<ResourceId> RESOURCE_ID =
            Codec.STRING.comapFlatMap(VillageCodecs::parseResourceId, ResourceId::toString);

    public static final Codec<VillageId> VILLAGE_ID = UUIDUtil.CODEC.xmap(VillageId::new, VillageId::value);

    private static final Codec<NavigableMap<ResourceId, Long>> STOCK = Codec.unboundedMap(RESOURCE_ID, Codec.LONG)
            .xmap(VillageCodecs::sorted, map -> map);

    public static final Codec<VillageSnapshot> SNAPSHOT = RecordCodecBuilder.create(instance -> instance.group(
            VILLAGE_ID.fieldOf("id").forGetter(VillageSnapshot::id),
            Codec.STRING.fieldOf("name").forGetter(VillageSnapshot::name),
            Codec.INT.fieldOf("population").forGetter(VillageSnapshot::population),
            STOCK.optionalFieldOf("stock", sorted(Map.of())).forGetter(VillageSnapshot::stock),
            Codec.LONG.fieldOf("random_state").forGetter(VillageSnapshot::randomState),
            Codec.LONG.fieldOf("simulated_until").forGetter(VillageSnapshot::simulatedUntil)
    ).apply(instance, VillageSnapshot::new));

    private VillageCodecs() {
    }

    private static DataResult<ResourceId> parseResourceId(String raw) {
        try {
            return DataResult.success(ResourceId.parse(raw));
        } catch (IllegalArgumentException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static NavigableMap<ResourceId, Long> sorted(Map<ResourceId, Long> map) {
        return new TreeMap<>(map);
    }
}
