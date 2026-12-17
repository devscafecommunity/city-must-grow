package com.devscafe.citymustgrow.common.persistence;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSnapshot;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * {@link VillageRepository} adapter backed by vanilla {@link SavedData}
 * ({@code data/citymustgrow_villages.dat} in each dimension's folder).
 *
 * <p>Saving a village only marks the data dirty; vanilla writes it with the world. The file
 * carries its own {@code format} number for future migrations of our schema. Vanilla data
 * fixers require a {@link DataFixTypes}; command storage is used because its fixers never
 * touch unknown keys.
 */
public final class VillagesSavedData extends SavedData implements VillageRepository {

    /**
     * 1: initial. 2: villages gain a site (center + landscape); format-1 entries get a legacy
     * site. 3: homes and workforce (absent in older files: 0 homes, empty workforce).
     * 4: rule policies (job modifiers, rule cooldowns); absent means none.
     * 5: work delivered physically since the last simulated day; absent means none.
     * 6: warehouse chest (position + goods last shown in it); absent means none yet.
     * 7: urban plan (reserved lots); absent means none.
     * 8: construction in progress (lot, blueprint, rotation, steps done); absent means none.
     * 9: the village's level; absent means a hamlet (it rises again on its own).
     * No migrations between formats while the mod is in early development: a field missing or
     * invalid takes its default, a village that cannot be read at all is isolated, never deleted.
     */
    public static final int FORMAT = 9;

    public static final Codec<VillagesSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.keeping(VillageCodecs.SNAPSHOT, "village").fieldOf("villages")
                    .forGetter(VillagesSavedData::kept)
    ).apply(instance, (format, kept) -> new VillagesSavedData(kept)));

    public static final SavedDataType<VillagesSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_villages", VillagesSavedData::new, CODEC,
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<VillageId, Village> villages = new TreeMap<>();
    /** Villages whose saved data could not be read: kept as they were, never simulated, never deleted. */
    private final List<Dynamic<?>> isolated;

    public VillagesSavedData() {
        this.isolated = List.of();
    }

    private VillagesSavedData(LenientCodecs.Kept<VillageSnapshot> kept) {
        kept.valid().stream().map(Village::restore).forEach(village -> villages.put(village.id(), village));
        this.isolated = kept.isolated();
    }

    /** How many villages could not be read and are kept aside untouched (see {@link LenientCodecs}). */
    public int isolatedCount() {
        return isolated.size();
    }

    @Override
    public Optional<Village> find(VillageId id) {
        return Optional.ofNullable(villages.get(id));
    }

    @Override
    public List<Village> all() {
        return List.copyOf(villages.values());
    }

    @Override
    public void save(Village village) {
        villages.put(village.id(), village);
        setDirty();
    }

    @Override
    public void remove(VillageId id) {
        villages.remove(id);
        setDirty();
    }

    private LenientCodecs.Kept<VillageSnapshot> kept() {
        return new LenientCodecs.Kept<>(villages.values().stream().map(Village::snapshot).toList(), isolated);
    }
}
