package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.core.arms.Arms;
import com.devscafe.citymustgrow.core.arms.Proficiency;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Every player's weapon proficiencies (decision armas-e-maos §5), kept with the overworld by UUID,
 * apart from the sheet. Proficiencies are saved by name: one this version does not know is skipped;
 * a player's entry that cannot be read is dropped rather than losing the others.
 */
public final class ArmsSavedData extends SavedData {

    public static final int FORMAT = 1;

    /** One player's proficiencies as saved. */
    private record Entry(UUID player, Map<String, Long> xp) {

        static Entry of(UUID player, Arms arms) {
            var xp = new TreeMap<String, Long>();
            arms.centiXp().forEach((proficiency, value) -> xp.put(proficiency.key(), value));
            return new Entry(player, xp);
        }

        Arms arms() {
            var known = new EnumMap<Proficiency, Long>(Proficiency.class);
            xp.forEach((name, value) -> Arrays.stream(Proficiency.values()).filter(each -> each.key().equals(name)).findFirst()
                    .ifPresent(each -> known.put(each, value)));
            return new Arms(known);
        }
    }

    private static final Codec<Entry> ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(Entry::player),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("xp", Map.of()).forGetter(Entry::xp)
    ).apply(instance, Entry::new));

    public static final Codec<ArmsSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(ENTRY, "arms").fieldOf("players").forGetter(ArmsSavedData::entries)
    ).apply(instance, (format, players) -> new ArmsSavedData(players)));

    public static final SavedDataType<ArmsSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_arms", ArmsSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<UUID, Arms> players = new LinkedHashMap<>();

    public ArmsSavedData() {
    }

    private ArmsSavedData(List<Entry> entries) {
        entries.forEach(entry -> players.put(entry.player(), entry.arms()));
    }

    private List<Entry> entries() {
        return players.entrySet().stream().map(entry -> Entry.of(entry.getKey(), entry.getValue())).toList();
    }

    /** {@code player}'s proficiencies; none yet if they never fought. */
    public Arms arms(UUID player) {
        return players.getOrDefault(player, Arms.NEW);
    }

    public void put(UUID player, Arms arms) {
        players.put(player, arms);
        setDirty();
    }
}
