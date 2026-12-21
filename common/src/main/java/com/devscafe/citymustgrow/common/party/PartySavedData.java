package com.devscafe.citymustgrow.common.party;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.party.Party;
import com.devscafe.citymustgrow.core.party.Prisoner;
import com.devscafe.citymustgrow.core.party.Progress;
import com.devscafe.citymustgrow.core.party.Stance;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The caravan master's world (decision mestre-da-caravana), kept with the overworld beside the
 * taverns' retinues: each player's party ({@link Party}: orders, progress, prisoners) and the gear
 * each of their companions was given, six stacks in {@code CompanionGearMenu}'s order (an empty one:
 * the troop's own kit).
 */
public final class PartySavedData extends SavedData {

    public static final int FORMAT = 1;
    /** Gear slots kept per companion. */
    public static final int GEAR = 6;

    private static <E extends Enum<E>> Codec<E> named(E[] values, String what) {
        return Codec.STRING.comapFlatMap(name -> Arrays.stream(values).filter(value -> value.name().equalsIgnoreCase(name)).findFirst()
                        .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "no " + what + " " + name)),
                value -> value.name().toLowerCase(Locale.ROOT));
    }

    private static final Codec<Map<Skill, Integer>> LEARNED = Codec.unboundedMap(Codec.STRING, Codec.INT).xmap(
            read -> {
                var learned = new EnumMap<Skill, Integer>(Skill.class);
                read.forEach((name, levels) -> Arrays.stream(Skill.values()).filter(skill -> skill.key().equals(name)).findFirst()
                        .ifPresent(skill -> learned.put(skill, Math.max(0, levels))));
                return learned;
            },
            learned -> {
                var written = new TreeMap<String, Integer>();
                learned.forEach((skill, levels) -> written.put(skill.key(), levels));
                return written;
            });

    private static final Codec<Progress> PROGRESS = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("xp").forGetter(Progress::xp),
            Codec.INT.fieldOf("level").forGetter(Progress::level),
            Codec.INT.fieldOf("points").forGetter(Progress::points),
            LEARNED.optionalFieldOf("learned", Map.of()).forGetter(Progress::learned)
    ).apply(instance, Progress::new));

    private static final Codec<Prisoner> PRISONER = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(Prisoner::id),
            VillageCodecs.RESOURCE_ID.fieldOf("persona").forGetter(Prisoner::persona),
            Codec.INT.fieldOf("tier").forGetter(Prisoner::tier),
            Codec.LONG.fieldOf("since").forGetter(Prisoner::since),
            Codec.LONG.fieldOf("tried_on").forGetter(Prisoner::triedOn)
    ).apply(instance, Prisoner::new));

    private static final Codec<Party> PARTY = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, named(Stance.values(), "stance")).optionalFieldOf("stances", Map.of())
                    .forGetter(Party::stances),
            Codec.unboundedMap(Codec.STRING, PROGRESS).optionalFieldOf("progress", Map.of()).forGetter(Party::progress),
            LenientCodecs.skipping(PRISONER, "prisoner").fieldOf("prisoners").forGetter(Party::prisoners),
            Codec.INT.fieldOf("next_prisoner").forGetter(Party::nextPrisoner),
            Codec.LONG.fieldOf("served_until").forGetter(Party::servedUntil)
    ).apply(instance, Party::new));

    private record Entry(UUID player, Party party, Map<String, List<ItemStack>> gear) {
    }

    private static final Codec<Entry> ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(Entry::player),
            PARTY.fieldOf("party").forGetter(Entry::party),
            Codec.unboundedMap(Codec.STRING, ItemStack.OPTIONAL_CODEC.listOf()).optionalFieldOf("gear", Map.of()).forGetter(Entry::gear)
    ).apply(instance, Entry::new));

    public static final Codec<PartySavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(ENTRY, "party").fieldOf("parties").forGetter(PartySavedData::entries)
    ).apply(instance, (format, entries) -> new PartySavedData(entries)));

    public static final SavedDataType<PartySavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_parties", PartySavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<UUID, Party> parties = new LinkedHashMap<>();
    private final Map<UUID, Map<String, List<ItemStack>>> gear = new LinkedHashMap<>();

    public PartySavedData() {
    }

    private PartySavedData(List<Entry> entries) {
        entries.forEach(entry -> {
            parties.put(entry.player(), entry.party());
            var kept = new TreeMap<String, List<ItemStack>>();
            entry.gear().forEach((member, stacks) -> kept.put(member, sized(stacks)));
            if (!kept.isEmpty()) {
                gear.put(entry.player(), kept);
            }
        });
    }

    private List<Entry> entries() {
        var players = new java.util.LinkedHashSet<UUID>(parties.keySet());
        players.addAll(gear.keySet());
        return players.stream().map(player -> new Entry(player, party(player), gear.getOrDefault(player, Map.of()))).toList();
    }

    /** {@code player}'s party; {@link Party#NONE} if they never had one. */
    public Party party(UUID player) {
        return parties.getOrDefault(player, Party.NONE);
    }

    public void put(UUID player, Party party) {
        if (!party.equals(parties.get(player))) {
            parties.put(player, party);
            setDirty();
        }
    }

    /** The gear {@code player} gave their companion {@code member}: {@link #GEAR} stacks, empty where none was. */
    public List<ItemStack> gear(UUID player, String member) {
        return gear.getOrDefault(player, Map.of()).getOrDefault(member, sized(List.of()));
    }

    /** The companions of {@code player} who were given gear. */
    public java.util.Set<String> geared(UUID player) {
        return java.util.Collections.unmodifiableSet(gear.getOrDefault(player, Map.of()).keySet());
    }

    /** {@code player}'s companion {@code member} wears {@code stacks} now (copied); none at all forgets them. */
    public void gear(UUID player, String member, List<ItemStack> stacks) {
        var kept = sized(stacks.stream().map(ItemStack::copy).toList());
        var mine = gear.computeIfAbsent(player, who -> new TreeMap<>());
        if (kept.stream().allMatch(ItemStack::isEmpty)) {
            mine.remove(member);
        } else {
            mine.put(member, kept);
        }
        if (mine.isEmpty()) {
            gear.remove(player);
        }
        setDirty();
    }

    /** {@link #GEAR} stacks: those given, padded with empties or cut. */
    private static List<ItemStack> sized(List<ItemStack> stacks) {
        var sized = new ArrayList<ItemStack>(GEAR);
        for (int slot = 0; slot < GEAR; slot++) {
            sized.add(slot < stacks.size() ? stacks.get(slot) : ItemStack.EMPTY);
        }
        return List.copyOf(sized);
    }
}
