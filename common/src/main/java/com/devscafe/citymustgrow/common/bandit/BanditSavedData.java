package com.devscafe.citymustgrow.common.bandit;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.core.bandit.Ledger;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The bandits' world (decision bandidos-e-desvantagem), kept with the overworld: each player's
 * encounters so far ({@link Ledger}), the hideouts looked at (standing, cleared, or a site no hut can
 * stand on) by their site's key, and the night each village was last raided. Bands are not kept:
 * their bodies are never saved, an encounter ends with the server.
 */
public final class BanditSavedData extends SavedData {

    public static final int FORMAT = 1;

    /** What became of a hideout's site. */
    public enum HutState { STANDING, CLEARED, UNSUITABLE }

    /**
     * A hideout's site as looked at.
     *
     * @param key       its site's key ({@code HutSites.Site#key}, or a debug key)
     * @param pos       its north-west corner at floor level
     * @param landscape the landscape it stands in (its bandits' troops)
     * @param state     standing, cleared or unsuitable
     * @param raised    the game tick it was raised (or found unsuitable)
     */
    public record Hut(long key, BlockPos pos, String landscape, HutState state, long raised) {

        public Hut with(HutState next) {
            return new Hut(key, pos, landscape, next, raised);
        }
    }

    private record LedgerEntry(UUID player, long lastTick, long day, int today) {
    }

    private record RaidEntry(String village, long day) {
    }

    private static final Codec<HutState> STATE = Codec.STRING.comapFlatMap(name -> java.util.Arrays.stream(HutState.values())
                    .filter(state -> state.name().equalsIgnoreCase(name)).findFirst().map(DataResult::success)
                    .orElseGet(() -> DataResult.error(() -> "no hideout state " + name)),
            state -> state.name().toLowerCase(Locale.ROOT));

    private static final Codec<Hut> HUT = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("key").forGetter(Hut::key),
            BlockPos.CODEC.fieldOf("pos").forGetter(Hut::pos),
            Codec.STRING.fieldOf("landscape").forGetter(Hut::landscape),
            STATE.fieldOf("state").forGetter(Hut::state),
            Codec.LONG.fieldOf("raised").forGetter(Hut::raised)
    ).apply(instance, Hut::new));

    private static final Codec<LedgerEntry> LEDGER = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(LedgerEntry::player),
            Codec.LONG.fieldOf("last_tick").forGetter(LedgerEntry::lastTick),
            Codec.LONG.fieldOf("day").forGetter(LedgerEntry::day),
            Codec.INT.fieldOf("today").forGetter(LedgerEntry::today)
    ).apply(instance, LedgerEntry::new));

    private static final Codec<RaidEntry> RAID = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("village").forGetter(RaidEntry::village),
            Codec.LONG.fieldOf("day").forGetter(RaidEntry::day)
    ).apply(instance, RaidEntry::new));

    public static final Codec<BanditSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(LEDGER, "bandit ledger").optionalFieldOf("ledgers", List.of()).forGetter(BanditSavedData::ledgerEntries),
            LenientCodecs.skipping(HUT, "bandit hideout").optionalFieldOf("huts", List.of()).forGetter(data -> List.copyOf(data.huts.values())),
            LenientCodecs.skipping(RAID, "bandit raid").optionalFieldOf("raids", List.of()).forGetter(BanditSavedData::raidEntries)
    ).apply(instance, (format, ledgers, huts, raids) -> new BanditSavedData(ledgers, huts, raids)));

    public static final SavedDataType<BanditSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_bandits", BanditSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<UUID, Ledger> ledgers = new LinkedHashMap<>();
    private final Map<Long, Hut> huts = new TreeMap<>();
    private final Map<String, Long> raids = new TreeMap<>();

    public BanditSavedData() {
    }

    private BanditSavedData(List<LedgerEntry> ledgers, List<Hut> huts, List<RaidEntry> raids) {
        ledgers.forEach(entry -> this.ledgers.put(entry.player(), new Ledger(entry.lastTick(), entry.day(), entry.today())));
        huts.forEach(hut -> this.huts.put(hut.key(), hut));
        raids.forEach(raid -> this.raids.put(raid.village(), raid.day()));
    }

    private List<LedgerEntry> ledgerEntries() {
        var entries = new ArrayList<LedgerEntry>();
        ledgers.forEach((player, ledger) -> entries.add(new LedgerEntry(player, ledger.lastTick(), ledger.day(), ledger.today())));
        return entries;
    }

    private List<RaidEntry> raidEntries() {
        return raids.entrySet().stream().map(entry -> new RaidEntry(entry.getKey(), entry.getValue())).toList();
    }

    /** {@code player}'s encounters so far. */
    public Ledger ledger(UUID player) {
        return ledgers.getOrDefault(player, Ledger.NONE);
    }

    public void put(UUID player, Ledger ledger) {
        ledgers.put(player, ledger);
        setDirty();
    }

    /** The hideout of site {@code key}, if it was looked at. */
    public Optional<Hut> hut(long key) {
        return Optional.ofNullable(huts.get(key));
    }

    /** Every hideout looked at, by key. */
    public Map<Long, Hut> huts() {
        return Collections.unmodifiableMap(huts);
    }

    /** The hideouts standing now. */
    public List<Hut> standing() {
        return huts.values().stream().filter(hut -> hut.state() == HutState.STANDING).toList();
    }

    public void put(Hut hut) {
        huts.put(hut.key(), hut);
        setDirty();
    }

    /** The day the village {@code village} was last raided, if ever. */
    public Optional<Long> lastRaid(String village) {
        return Optional.ofNullable(raids.get(village));
    }

    public void raided(String village, long day) {
        raids.put(village, day);
        setDirty();
    }
}
