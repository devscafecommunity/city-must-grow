package com.devscafe.citymustgrow.common.sheet;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Every player's character sheet (decision ficha-do-jogador §5), kept with the overworld by UUID,
 * and the commander of each village (the last player to use its strategist's table). Skills and
 * practices are saved by name: a name this version does not know is skipped, a sheet that cannot be
 * read at all is dropped (the player starts it again) rather than losing the world's other sheets.
 */
public final class SheetSavedData extends SavedData {

    public static final int FORMAT = 1;

    /** One player's sheet as saved. */
    private record Entry(UUID player, Map<String, Long> xp, List<String> perks, Map<String, Long> tallies) {

        static Entry of(UUID player, Sheet sheet) {
            var xp = new TreeMap<String, Long>();
            sheet.centiXp().forEach((skill, value) -> xp.put(skill.key(), value));
            var tallies = new TreeMap<String, Long>();
            sheet.tallies().forEach((practice, value) -> tallies.put(practice.name().toLowerCase(Locale.ROOT), value));
            return new Entry(player, xp, sheet.perks(), tallies);
        }

        Sheet sheet() {
            return new Sheet(known(Skill.class, Skill.values(), xp), perks, known(Practice.class, Practice.values(), tallies));
        }
    }

    private static <E extends Enum<E>> Map<E, Long> known(Class<E> type, E[] values, Map<String, Long> saved) {
        var map = new EnumMap<E, Long>(type);
        saved.forEach((name, value) -> Arrays.stream(values).filter(each -> each.name().equalsIgnoreCase(name)).findFirst()
                .ifPresent(each -> map.put(each, value)));
        return map;
    }

    private static final Codec<Entry> ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(Entry::player),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("xp", Map.of()).forGetter(Entry::xp),
            Codec.STRING.listOf().optionalFieldOf("perks", List.of()).forGetter(Entry::perks),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("tallies", Map.of()).forGetter(Entry::tallies)
    ).apply(instance, Entry::new));

    public static final Codec<SheetSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(ENTRY, "sheet").fieldOf("players").forGetter(SheetSavedData::entries),
            Codec.unboundedMap(Codec.STRING, UUIDUtil.CODEC).optionalFieldOf("commanders", Map.of())
                    .forGetter(data -> new TreeMap<>(data.commanders))
    ).apply(instance, (format, players, commanders) -> new SheetSavedData(players, commanders)));

    public static final SavedDataType<SheetSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_sheets", SheetSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<UUID, Sheet> sheets = new LinkedHashMap<>();
    /** By village id (as text): the player who commands it. */
    private final Map<String, UUID> commanders = new LinkedHashMap<>();

    public SheetSavedData() {
    }

    private SheetSavedData(List<Entry> players, Map<String, UUID> commanders) {
        players.forEach(entry -> sheets.put(entry.player(), entry.sheet()));
        this.commanders.putAll(commanders);
    }

    private List<Entry> entries() {
        return sheets.entrySet().stream().map(entry -> Entry.of(entry.getKey(), entry.getValue())).toList();
    }

    /** {@code player}'s sheet; a new one if they have none yet. */
    public Sheet sheet(UUID player) {
        return sheets.getOrDefault(player, Sheet.NEW);
    }

    public void put(UUID player, Sheet sheet) {
        sheets.put(player, sheet);
        setDirty();
    }

    /** The player who commands {@code village}, if anyone does. */
    public Optional<UUID> commander(VillageId village) {
        return Optional.ofNullable(commanders.get(village.value().toString()));
    }

    public void command(VillageId village, UUID player) {
        if (!player.equals(commanders.put(village.value().toString(), player))) {
            setDirty();
        }
    }
}
