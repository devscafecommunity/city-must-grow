package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * What each soldier has learned (decision {@code arvores-de-tropas} §4), {@code data/citymustgrow_troops.dat}
 * per dimension: its experience and the branch the player chose for it, keyed by its body (the same
 * body throughout, from villager to soldier and back, so it is the person's), and the last day each
 * village counted its soldiers' service. Kept apart from the rosters; a world from before it starts
 * with nothing learned.
 */
public final class TroopsSavedData extends SavedData {

    /** 1: experience and choice per soldier, last day counted per village. */
    public static final int FORMAT = 1;

    /** One soldier's service: experience towards its next troop, and the branch chosen for it. */
    public record Service(UUID soldier, long xp, Optional<ResourceId> choice) {

        static final Codec<Service> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.fieldOf("soldier").forGetter(Service::soldier),
                Codec.LONG.lenientOptionalFieldOf("xp", 0L).forGetter(Service::xp),
                VillageCodecs.RESOURCE_ID.lenientOptionalFieldOf("choice").forGetter(Service::choice)
        ).apply(instance, Service::new));
    }

    private record Counted(VillageId village, long day) {

        static final Codec<Counted> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.xmap(VillageId::new, VillageId::value).fieldOf("village").forGetter(Counted::village),
                Codec.LONG.fieldOf("day").forGetter(Counted::day)
        ).apply(instance, Counted::new));
    }

    public static final Codec<TroopsSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.lenientOptionalFieldOf("format", FORMAT).forGetter(data -> FORMAT),
            LenientCodecs.skipping(Service.CODEC, "soldier's service").lenientOptionalFieldOf("soldiers", List.of())
                    .forGetter(data -> List.copyOf(data.soldiers.values())),
            LenientCodecs.skipping(Counted.CODEC, "village's day of service").lenientOptionalFieldOf("days", List.of())
                    .forGetter(data -> data.days.entrySet().stream().map(day -> new Counted(day.getKey(), day.getValue())).toList())
    ).apply(instance, (format, soldiers, days) -> new TroopsSavedData(soldiers, days)));

    public static final SavedDataType<TroopsSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_troops", TroopsSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<UUID, Service> soldiers = new TreeMap<>();
    private final TreeMap<VillageId, Long> days = new TreeMap<>();

    public TroopsSavedData() {
    }

    private TroopsSavedData(List<Service> soldiers, List<Counted> days) {
        soldiers.forEach(service -> this.soldiers.put(service.soldier(), service));
        days.forEach(counted -> this.days.put(counted.village(), counted.day()));
    }

    public Service of(UUID soldier) {
        return soldiers.getOrDefault(soldier, new Service(soldier, 0, Optional.empty()));
    }

    public long xp(UUID soldier) {
        return of(soldier).xp();
    }

    public Optional<ResourceId> choice(UUID soldier) {
        return of(soldier).choice();
    }

    /** The soldier earned {@code xp} more. */
    public void earn(UUID soldier, long xp) {
        if (xp <= 0) {
            return;
        }
        var service = of(soldier);
        soldiers.put(soldier, new Service(soldier, service.xp() + xp, service.choice()));
        setDirty();
    }

    /** The soldier was upgraded: {@code xpLeft} carries over, and the choice made for it is spent. */
    public void upgraded(UUID soldier, long xpLeft) {
        soldiers.put(soldier, new Service(soldier, Math.max(0, xpLeft), Optional.empty()));
        setDirty();
    }

    /** The branch the player chose for the soldier; empty: the village chooses. */
    public void choose(UUID soldier, Optional<ResourceId> branch) {
        var service = of(soldier);
        soldiers.put(soldier, new Service(soldier, service.xp(), branch));
        setDirty();
    }

    /** The soldier is gone (fallen, discharged): what it learned goes with it. */
    public void forget(UUID soldier) {
        if (soldiers.remove(soldier) != null) {
            setDirty();
        }
    }

    /** The last day the village counted its soldiers' service, if it ever did. */
    public OptionalLong countedDay(VillageId village) {
        var day = days.get(village);
        return day == null ? OptionalLong.empty() : OptionalLong.of(day);
    }

    public void counted(VillageId village, long day) {
        days.put(village, day);
        setDirty();
    }
}
