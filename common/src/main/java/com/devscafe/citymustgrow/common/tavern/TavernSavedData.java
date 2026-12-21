package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The taverns' world (decision tavernas-e-mercenarios §9), kept with the overworld: each player's
 * retinue by UUID, and the bands hired from each tavern this week (gone for everyone). Who has a
 * companion is read from the retinues, so a companion is never with two players. Bodies are not
 * kept: a follower's body is never saved with the world, it is given again near its player.
 */
public final class TavernSavedData extends SavedData {

    public static final int FORMAT = 1;

    private static final Codec<Retinue.Member> MEMBER = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(Retinue.Member::id),
            Codec.STRING.comapFlatMap(TavernSavedData::kind, kind -> kind.name().toLowerCase(Locale.ROOT))
                    .fieldOf("kind").forGetter(Retinue.Member::kind),
            VillageCodecs.RESOURCE_ID.fieldOf("troop").forGetter(Retinue.Member::troop),
            Codec.INT.fieldOf("wage").forGetter(Retinue.Member::wage),
            Codec.LONG.fieldOf("since").forGetter(Retinue.Member::since)
    ).apply(instance, Retinue.Member::new));

    private static com.mojang.serialization.DataResult<Retinue.Kind> kind(String name) {
        return java.util.Arrays.stream(Retinue.Kind.values()).filter(kind -> kind.name().equalsIgnoreCase(name)).findFirst()
                .map(com.mojang.serialization.DataResult::success)
                .orElseGet(() -> com.mojang.serialization.DataResult.error(() -> "no follower of kind " + name));
    }

    private record Entry(UUID player, List<Retinue.Member> members, long paidUntil, int nextNumber) {

        Retinue retinue() {
            return new Retinue(members, paidUntil, nextNumber);
        }
    }

    private static final Codec<Entry> ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(Entry::player),
            LenientCodecs.skipping(MEMBER, "follower").fieldOf("members").forGetter(Entry::members),
            Codec.LONG.fieldOf("paid_until").forGetter(Entry::paidUntil),
            Codec.INT.fieldOf("next_number").forGetter(Entry::nextNumber)
    ).apply(instance, Entry::new));

    public static final Codec<TavernSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(ENTRY, "retinue").fieldOf("retinues").forGetter(TavernSavedData::entries),
            Codec.STRING.listOf().optionalFieldOf("hired", List.of()).forGetter(data -> List.copyOf(data.hired))
    ).apply(instance, (format, retinues, hired) -> new TavernSavedData(retinues, hired)));

    public static final SavedDataType<TavernSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_taverns", TavernSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<UUID, Retinue> retinues = new LinkedHashMap<>();
    /** {@code <village>/<week>/<band>}: the bands hired, this week and last. */
    private final TreeSet<String> hired = new TreeSet<>();

    public TavernSavedData() {
    }

    private TavernSavedData(List<Entry> entries, List<String> hired) {
        entries.forEach(entry -> {
            try {
                retinues.put(entry.player(), entry.retinue());
            } catch (IllegalArgumentException unreadable) {
                // Two followers of one id: the retinue is dropped rather than the world's others.
                com.devscafe.citymustgrow.common.CityMustGrow.LOG.warn("a retinue of {} did not read: {}", entry.player(),
                        unreadable.getMessage());
            }
        });
        this.hired.addAll(hired);
    }

    private List<Entry> entries() {
        return retinues.entrySet().stream()
                .map(entry -> new Entry(entry.getKey(), entry.getValue().members(), entry.getValue().paidUntil(),
                        entry.getValue().nextNumber()))
                .toList();
    }

    /** {@code player}'s retinue; none if no one follows them. */
    public Retinue retinue(UUID player) {
        return retinues.getOrDefault(player, Retinue.NONE);
    }

    /** Every player with someone following. */
    public Map<UUID, Retinue> retinues() {
        return java.util.Collections.unmodifiableMap(retinues);
    }

    public void put(UUID player, Retinue retinue) {
        if (retinue.members().isEmpty()) {
            retinues.remove(player);
        } else {
            retinues.put(player, retinue);
        }
        setDirty();
    }

    /** The player the companion {@code id} follows, if any. */
    public Optional<UUID> owner(String id) {
        return retinues.entrySet().stream().filter(entry -> entry.getValue().has(id)).map(Map.Entry::getKey).findFirst();
    }

    /** The ids of the companions who follow someone. */
    public java.util.Set<String> taken() {
        var taken = new TreeSet<String>();
        retinues.values().forEach(retinue -> retinue.members().stream()
                .filter(member -> member.kind() == Retinue.Kind.COMPANION).forEach(member -> taken.add(member.id())));
        return taken;
    }

    /** Whether band {@code band} of {@code village}'s tavern was hired in {@code week}. */
    public boolean hired(VillageId village, long week, int band) {
        return hired.contains(key(village, week, band));
    }

    /** Band {@code band} of {@code village}'s tavern is hired for {@code week}; weeks before the last are forgotten. */
    public void hire(VillageId village, long week, int band) {
        hired.add(key(village, week, band));
        hired.removeIf(entry -> weekOf(entry) < week - 1);
        setDirty();
    }

    private static String key(VillageId village, long week, int band) {
        return village.value() + "/" + week + "/" + band;
    }

    private static long weekOf(String key) {
        var parts = key.split("/");
        try {
            return parts.length == 3 ? Long.parseLong(parts[1]) : Long.MIN_VALUE;
        } catch (NumberFormatException unreadable) {
            return Long.MIN_VALUE;
        }
    }
}
