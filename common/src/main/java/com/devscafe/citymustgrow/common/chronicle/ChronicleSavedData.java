package com.devscafe.citymustgrow.common.chronicle;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.core.chronicle.DayLedger;
import com.devscafe.citymustgrow.core.chronicle.DayLedgers;
import com.devscafe.citymustgrow.core.chronicle.Fallen;
import com.devscafe.citymustgrow.core.chronicle.Sky;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * What each village saw in its recent days (decision {@code lore-e-cronicas.md}),
 * {@code data/citymustgrow_days.dat} per dimension: one {@link DayLedger} a day, the last
 * {@link DayLedgers#DAYS_KEPT}, kept apart from the village's snapshot. A world from before it starts
 * with no days seen: its chronicle is told from its entries alone. A village that is forgotten keeps
 * its days here, for the pages of its end.
 */
public final class ChronicleSavedData extends SavedData {

    /** 1: days per village. */
    public static final int FORMAT = 1;

    private record Foe(String kind, long count) {

        static final Codec<Foe> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("kind").forGetter(Foe::kind),
                Codec.LONG.fieldOf("count").forGetter(Foe::count)
        ).apply(instance, Foe::new));
    }

    static final Codec<Fallen> FALLEN = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(Fallen::name),
            Codec.BOOL.lenientOptionalFieldOf("guard", false).forGetter(Fallen::guard),
            Codec.STRING.lenientOptionalFieldOf("cause", Fallen.MISFORTUNE).forGetter(Fallen::cause)
    ).apply(instance, Fallen::new));

    private static final Codec<Sky> SKY = Codec.STRING.xmap(
            name -> java.util.Arrays.stream(Sky.values()).filter(sky -> sky.key().equals(name)).findFirst().orElse(Sky.CLEAR),
            Sky::key);

    static final Codec<DayLedger> DAY = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("day").forGetter(DayLedger::day),
            Codec.BOOL.lenientOptionalFieldOf("seen", false).forGetter(DayLedger::seen),
            SKY.lenientOptionalFieldOf("sky", Sky.CLEAR).forGetter(DayLedger::sky),
            LenientCodecs.skipping(Foe.CODEC, "foe of the day").lenientOptionalFieldOf("foes", List.of())
                    .forGetter(day -> day.foesInOrder().entrySet().stream().map(foe -> new Foe(foe.getKey(), foe.getValue())).toList()),
            Codec.BOOL.lenientOptionalFieldOf("night", false).forGetter(DayLedger::night),
            Codec.LONG.lenientOptionalFieldOf("repelled", 0L).forGetter(DayLedger::repelled),
            LenientCodecs.skipping(FALLEN, "fallen of the day").lenientOptionalFieldOf("fallen", List.of())
                    .forGetter(DayLedger::fallen),
            Codec.STRING.lenientOptionalFieldOf("condition", "").forGetter(DayLedger::condition),
            Codec.INT.lenientOptionalFieldOf("population", -1).forGetter(DayLedger::population)
    ).apply(instance, (day, seen, sky, foes, night, repelled, fallen, condition, population) -> new DayLedger(day, seen, sky,
            foes.stream().collect(Collectors.toMap(Foe::kind, Foe::count, Long::sum, TreeMap::new)), night, repelled, fallen,
            condition, population)));

    private record Village(VillageId village, List<DayLedger> days) {

        static final Codec<Village> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.xmap(VillageId::new, VillageId::value).fieldOf("village").forGetter(Village::village),
                LenientCodecs.skipping(DAY, "day seen").lenientOptionalFieldOf("days", List.of()).forGetter(Village::days)
        ).apply(instance, Village::new));
    }

    public static final Codec<ChronicleSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.lenientOptionalFieldOf("format", FORMAT).forGetter(data -> FORMAT),
            LenientCodecs.skipping(Village.CODEC, "village's days").lenientOptionalFieldOf("villages", List.of())
                    .forGetter(data -> data.villages.entrySet().stream()
                            .map(entry -> new Village(entry.getKey(), entry.getValue().days())).toList())
    ).apply(instance, (format, villages) -> new ChronicleSavedData(villages)));

    public static final SavedDataType<ChronicleSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_days", ChronicleSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<VillageId, DayLedgers> villages = new TreeMap<>();

    public ChronicleSavedData() {
    }

    private ChronicleSavedData(List<Village> saved) {
        saved.forEach(village -> villages.computeIfAbsent(village.village(), id -> new DayLedgers()).restore(village.days()));
    }

    public static ChronicleSavedData of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    /** Writes {@code fact} in {@code village}'s ledger of {@code day}. */
    public DayLedger note(VillageId village, long day, UnaryOperator<DayLedger> fact) {
        var written = villages.computeIfAbsent(village, id -> new DayLedgers()).note(day, fact);
        setDirty();
        return written;
    }

    /** The village's days seen, oldest first; none for a village never looked at. */
    public List<DayLedger> days(VillageId village) {
        var ledgers = villages.get(village);
        return ledgers == null ? List.of() : ledgers.days();
    }

    /** The villages with days kept. */
    public Map<VillageId, Integer> villages() {
        var counts = new TreeMap<VillageId, Integer>();
        villages.forEach((id, ledgers) -> counts.put(id, ledgers.days().size()));
        return counts;
    }
}
