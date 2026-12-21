package com.devscafe.citymustgrow.common.governance;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.core.governance.Decree;
import com.devscafe.citymustgrow.core.governance.Realms;
import com.devscafe.citymustgrow.core.governance.Reign;
import com.devscafe.citymustgrow.core.governance.Tax;
import com.devscafe.citymustgrow.core.governance.Unrest;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The realms of the world (decision direito-de-reinar), kept with the overworld in their own file
 * ({@code citymustgrow_realms.dat}), without touching the villages' snapshot: every royal village's
 * reign. A reign that cannot be read is skipped and logged; the rest load.
 */
public final class RealmsSavedData extends SavedData {

    public static final int FORMAT = 1;

    private static <E extends Enum<E>> Codec<E> named(E[] values, String what) {
        return Codec.STRING.comapFlatMap(name -> Arrays.stream(values).filter(value -> value.name().equalsIgnoreCase(name))
                        .findFirst().map(DataResult::success).orElseGet(() -> DataResult.error(() -> "no " + what + " " + name)),
                value -> value.name().toLowerCase(Locale.ROOT));
    }

    private static final Codec<Tax> TAX = named(Tax.values(), "tax");
    private static final Codec<Decree> DECREE = named(Decree.values(), "decree");
    private static final Codec<Unrest> STAGE = named(Unrest.values(), "stage");
    private static final Codec<VillageId> VILLAGE = UUIDUtil.CODEC.xmap(VillageId::new, VillageId::value);

    /** The counters of a reign, apart so neither codec passes the builder's limit. */
    private record Counters(long purse, long lastDay, int lowDays, long lastRiotDay, int unpaidDays, int garrison) {

        static final Codec<Counters> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.optionalFieldOf("purse", 0L).forGetter(Counters::purse),
                Codec.LONG.fieldOf("last_day").forGetter(Counters::lastDay),
                Codec.INT.optionalFieldOf("low_days", 0).forGetter(Counters::lowDays),
                Codec.LONG.optionalFieldOf("last_riot_day", Reign.NEVER).forGetter(Counters::lastRiotDay),
                Codec.INT.optionalFieldOf("unpaid_days", 0).forGetter(Counters::unpaidDays),
                Codec.INT.optionalFieldOf("garrison", Reign.FREE).forGetter(Counters::garrison)
        ).apply(instance, Counters::new));
    }

    static final Codec<Reign> REIGN = RecordCodecBuilder.create(instance -> instance.group(
            VILLAGE.fieldOf("village").forGetter(Reign::village),
            UUIDUtil.CODEC.fieldOf("king").forGetter(Reign::king),
            Codec.STRING.optionalFieldOf("king_name", "").forGetter(Reign::kingName),
            Codec.LONG.fieldOf("crowned_day").forGetter(Reign::crownedDay),
            Codec.INT.fieldOf("contentment").forGetter(Reign::contentment),
            STAGE.optionalFieldOf("stage", Unrest.CALM).forGetter(Reign::stage),
            TAX.optionalFieldOf("tax", Tax.NONE).forGetter(Reign::tax),
            DECREE.optionalFieldOf("decree").forGetter(Reign::decree),
            Codec.LONG.optionalFieldOf("decree_until", 0L).forGetter(Reign::decreeUntil),
            Counters.CODEC.fieldOf("counters").forGetter(reign -> new Counters(reign.purse(), reign.lastDay(), reign.lowDays(),
                    reign.lastRiotDay(), reign.unpaidDays(), reign.garrison()))
    ).apply(instance, (village, king, name, crowned, contentment, stage, tax, decree, until, counters) -> new Reign(village,
            king, name, crowned, contentment, stage, tax, decree, until, counters.purse(), counters.lastDay(), counters.lowDays(),
            counters.lastRiotDay(), counters.unpaidDays(), counters.garrison())));

    public static final Codec<RealmsSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(REIGN, "reign").optionalFieldOf("reigns", List.of()).forGetter(data -> data.realms.all())
    ).apply(instance, (format, reigns) -> new RealmsSavedData(reigns)));

    public static final SavedDataType<RealmsSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_realms", RealmsSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Realms realms;

    public RealmsSavedData() {
        this(List.of());
    }

    private RealmsSavedData(List<Reign> reigns) {
        this.realms = new Realms(reigns);
    }

    /** The realms; whoever changes them calls {@link #changed}. */
    public Realms realms() {
        return realms;
    }

    /** Marks the data for saving. */
    public void changed() {
        setDirty();
    }

    /** Puts {@code reign} in force and marks the data for saving. */
    public void put(Reign reign) {
        realms.put(reign);
        setDirty();
    }

    /** The village has no king any more. */
    public void end(VillageId village) {
        realms.end(village);
        setDirty();
    }

    /** The reign of {@code village}, if it is royal. */
    public Optional<Reign> reign(VillageId village) {
        return realms.reign(village);
    }

    /** The villages {@code king} reigns over. */
    public List<Reign> of(UUID king) {
        return realms.of(king);
    }
}
