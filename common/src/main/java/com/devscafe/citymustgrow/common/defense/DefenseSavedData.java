package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The guards each village hired ({@code data/citymustgrow_defense.dat} per dimension): the iron
 * golems it paid for stay its guards wherever they wander, and the last hire time keeps a village
 * from paying twice in a row. Kept apart from the village data so defense can evolve on its own.
 */
public final class DefenseSavedData extends SavedData {

    /**
     * 1: hired guards and last hire time per village. 2: the founding garrison given, the spotter.
     * 3: the dark spots the spotter marked for lamps, and the lamps lit.
     */
    public static final int FORMAT = 3;

    private record Roster(VillageId village, List<UUID> guards, long lastHire, boolean garrisoned,
                          Optional<UUID> spotter, List<Position> marks, int lamps) {

        Roster(VillageId village, List<UUID> guards, long lastHire, boolean garrisoned, Optional<UUID> spotter) {
            this(village, guards, lastHire, garrisoned, spotter, List.of(), 0);
        }

        static final Codec<Roster> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.xmap(VillageId::new, VillageId::value).fieldOf("village").forGetter(Roster::village),
                UUIDUtil.STRING_CODEC.listOf().fieldOf("guards").forGetter(Roster::guards),
                Codec.LONG.fieldOf("last_hire").forGetter(Roster::lastHire),
                Codec.BOOL.lenientOptionalFieldOf("garrisoned", false).forGetter(Roster::garrisoned),
                UUIDUtil.STRING_CODEC.lenientOptionalFieldOf("spotter").forGetter(Roster::spotter),
                VillageCodecs.POSITION.listOf().lenientOptionalFieldOf("marks", List.of()).forGetter(Roster::marks),
                Codec.INT.lenientOptionalFieldOf("lamps", 0).forGetter(Roster::lamps)
        ).apply(instance, Roster::new));

        Roster withGuards(List<UUID> others, long hiredAt) {
            return new Roster(village, others, hiredAt, garrisoned, spotter, marks, lamps);
        }

        Roster withMarks(List<Position> pending, int lit) {
            return new Roster(village, guards, lastHire, garrisoned, spotter, List.copyOf(pending), lit);
        }
    }

    public static final Codec<DefenseSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(Roster.CODEC, "defense roster").fieldOf("rosters").forGetter(data -> List.copyOf(data.rosters.values()))
    ).apply(instance, (format, rosters) -> new DefenseSavedData(rosters)));

    public static final SavedDataType<DefenseSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_defense", DefenseSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    /** Last hire of a village that never hired. */
    private static final long NEVER = Long.MIN_VALUE;

    private final TreeMap<VillageId, Roster> rosters = new TreeMap<>();

    public DefenseSavedData() {
    }

    private DefenseSavedData(List<Roster> rosters) {
        rosters.forEach(roster -> this.rosters.put(roster.village(), roster));
    }

    public List<UUID> hired(VillageId village) {
        return Optional.ofNullable(rosters.get(village)).map(Roster::guards).orElse(List.of());
    }

    public OptionalLong lastHire(VillageId village) {
        var roster = rosters.get(village);
        return roster == null || roster.lastHire() == NEVER ? OptionalLong.empty() : OptionalLong.of(roster.lastHire());
    }

    public void hire(VillageId village, UUID guard, long now) {
        var guards = Stream.concat(hired(village).stream(), Stream.of(guard)).toList();
        rosters.put(village, roster(village).withGuards(guards, now));
        setDirty();
    }

    /** Whether the village was given its founding garrison (guards and spotter, free). */
    public boolean garrisoned(VillageId village) {
        return roster(village).garrisoned();
    }

    public void markGarrisoned(VillageId village, long now) {
        var roster = roster(village);
        rosters.put(village, new Roster(village, roster.guards(), now, true, roster.spotter(), roster.marks(), roster.lamps()));
        setDirty();
    }

    public Optional<UUID> spotter(VillageId village) {
        return roster(village).spotter();
    }

    /** The village's spotter from now on; empty: it has none (gone). */
    public void setSpotter(VillageId village, Optional<UUID> spotter) {
        var roster = roster(village);
        rosters.put(village, new Roster(village, roster.guards(), roster.lastHire(), roster.garrisoned(), spotter,
                roster.marks(), roster.lamps()));
        setDirty();
    }

    /** Dark spots the spotter marked with a post, waiting for the builder to light them. */
    public List<Position> marks(VillageId village) {
        return roster(village).marks();
    }

    /** Lamps the village has lit. */
    public int lamps(VillageId village) {
        return roster(village).lamps();
    }

    public void mark(VillageId village, Position spot) {
        var roster = roster(village);
        if (roster.marks().contains(spot)) {
            return;
        }
        rosters.put(village, roster.withMarks(Stream.concat(roster.marks().stream(), Stream.of(spot)).toList(), roster.lamps()));
        setDirty();
    }

    /** The mark is gone: lit ({@code lit}), or its post was taken away. */
    public void unmark(VillageId village, Position spot, boolean lit) {
        var roster = roster(village);
        if (!roster.marks().contains(spot)) {
            return;
        }
        rosters.put(village, roster.withMarks(roster.marks().stream().filter(mark -> !mark.equals(spot)).toList(),
                roster.lamps() + (lit ? 1 : 0)));
        setDirty();
    }

    private Roster roster(VillageId village) {
        return rosters.getOrDefault(village, new Roster(village, List.of(), NEVER, false, Optional.empty()));
    }

    /** The guard is gone (killed or vanished): the village no longer counts it. */
    public void dismiss(VillageId village, UUID guard) {
        var roster = rosters.get(village);
        if (roster == null || !roster.guards().contains(guard)) {
            return;
        }
        var guards = roster.guards().stream().filter(id -> !id.equals(guard)).toList();
        rosters.put(village, roster.withGuards(guards, roster.lastHire()));
        setDirty();
    }
}
