package com.devscafe.citymustgrow.common.persistence;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Census;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Fortune;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Life;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Policies;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Storehouse;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.village.VillageSnapshot;
import com.devscafe.citymustgrow.core.village.Wedding;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.ExtraCodecs;

/** Vanilla {@link Codec}s for the core's value types: the bridge between domain and NBT. */
public final class VillageCodecs {

    public static final Codec<ResourceId> RESOURCE_ID =
            Codec.STRING.comapFlatMap(VillageCodecs::parseResourceId, ResourceId::toString);

    public static final Codec<VillageId> VILLAGE_ID = UUIDUtil.CODEC.xmap(VillageId::new, VillageId::value);

    public static final Codec<Position> POSITION = BlockPos.CODEC.xmap(
            pos -> new Position(pos.getX(), pos.getY(), pos.getZ()),
            position -> new BlockPos(position.x(), position.y(), position.z()));

    public static final Codec<Landscape> LANDSCAPE = Codec.STRING.comapFlatMap(
            VillageCodecs::parseLandscape, landscape -> landscape.name().toLowerCase(Locale.ROOT));

    public static final Codec<VillageSite> SITE = RecordCodecBuilder.create(instance -> instance.group(
            POSITION.fieldOf("center").forGetter(VillageSite::center),
            LANDSCAPE.fieldOf("landscape").forGetter(VillageSite::landscape)
    ).apply(instance, VillageSite::new));

    /** Site assumed for villages saved by format 1, which had no site yet. */
    static final VillageSite LEGACY_SITE = VillageSite.at(Position.ORIGIN, Landscape.PLAINS);

    private static final Codec<NavigableMap<ResourceId, Long>> STOCK = Codec.unboundedMap(RESOURCE_ID, Codec.LONG)
            .xmap(VillageCodecs::sorted, map -> map);

    private static final Codec<Policies.JobModifier> JOB_MODIFIER = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("factor").forGetter(Policies.JobModifier::factor),
            Codec.LONG.fieldOf("expires_on_day").forGetter(Policies.JobModifier::expiresOnDay)
    ).apply(instance, Policies.JobModifier::new));

    private static final Codec<NavigableMap<ResourceId, Policies.JobModifier>> JOB_MODIFIERS =
            Codec.unboundedMap(RESOURCE_ID, JOB_MODIFIER).xmap(VillageCodecs::sorted, map -> map);

    private static final Codec<NavigableMap<ResourceId, Long>> LONG_BY_ID =
            Codec.unboundedMap(RESOURCE_ID, Codec.LONG).xmap(VillageCodecs::sorted, map -> map);

    private static final Codec<NavigableMap<ResourceId, Integer>> WORKFORCE =
            Codec.unboundedMap(RESOURCE_ID, Codec.INT).xmap(VillageCodecs::sorted, map -> map);

    public static final Codec<Storehouse> STOREHOUSE = POSITION.fieldOf("chest").codec()
            .xmap(Storehouse::new, Storehouse::chest);

    public static final Codec<Lot> LOT = RecordCodecBuilder.create(instance -> instance.group(
            RESOURCE_ID.fieldOf("building").forGetter(Lot::building),
            POSITION.fieldOf("origin").forGetter(Lot::origin),
            ExtraCodecs.POSITIVE_INT.fieldOf("width").forGetter(Lot::width),
            ExtraCodecs.POSITIVE_INT.fieldOf("depth").forGetter(Lot::depth)
    ).apply(instance, Lot::new));

    /** The building an improvement takes the place of. */
    private static final Codec<Construction.Replaced> REPLACED = RecordCodecBuilder.create(instance -> instance.group(
            LOT.fieldOf("lot").forGetter(Construction.Replaced::lot),
            RESOURCE_ID.fieldOf("blueprint").forGetter(Construction.Replaced::blueprint),
            Codec.intRange(0, 3).fieldOf("rotation").forGetter(Construction.Replaced::rotation)
    ).apply(instance, Construction.Replaced::new));

    public static final Codec<Construction.State> CONSTRUCTION = RecordCodecBuilder.create(instance -> instance.group(
            LOT.fieldOf("lot").forGetter(Construction.State::lot),
            RESOURCE_ID.fieldOf("blueprint").forGetter(Construction.State::blueprint),
            Codec.intRange(0, 3).fieldOf("rotation").forGetter(Construction.State::rotation),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("steps_done").forGetter(Construction.State::stepsDone),
            Codec.BOOL.lenientOptionalFieldOf("repair", false).forGetter(Construction.State::repair),
            REPLACED.lenientOptionalFieldOf("replaces").forGetter(Construction.State::replaces),
            REPLACED.listOf().lenientOptionalFieldOf("absorbs", List.of()).forGetter(Construction.State::absorbs),
            Codec.BOOL.lenientOptionalFieldOf("demolition", false).forGetter(Construction.State::demolition)
    ).apply(instance, Construction.State::new));

    public static final Codec<Chronicle.Entry> CHRONICLE_ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("day").forGetter(Chronicle.Entry::day),
            Codec.STRING.fieldOf("key").forGetter(Chronicle.Entry::key),
            Codec.LONG.fieldOf("amount").forGetter(Chronicle.Entry::amount)
    ).apply(instance, Chronicle.Entry::new));

    private static final Codec<Incidents.Kind> INCIDENT_KIND = Codec.STRING.comapFlatMap(
            key -> Incidents.Kind.of(key).map(DataResult::success)
                    .orElseGet(() -> DataResult.error(() -> "unknown incident: " + key)),
            Incidents.Kind::key);

    public static final Codec<Incidents.Count> INCIDENT = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("day").forGetter(Incidents.Count::day),
            INCIDENT_KIND.fieldOf("kind").forGetter(Incidents.Count::kind),
            Codec.LONG.fieldOf("amount").forGetter(Incidents.Count::amount)
    ).apply(instance, Incidents.Count::new));

    /**
     * A village saved before villages declined never fell: its peak is its level, set when it is
     * restored; one saved before its founding day was kept was founded long ago.
     */
    public static final Codec<Fortune.State> FORTUNE = RecordCodecBuilder.create(instance -> instance.group(
            ExtraCodecs.POSITIVE_INT.lenientOptionalFieldOf("peak", Fortune.State.NEW.peak()).forGetter(Fortune.State::peak),
            ExtraCodecs.NON_NEGATIVE_INT.lenientOptionalFieldOf("short_days", 0).forGetter(Fortune.State::shortDays),
            Codec.LONG.lenientOptionalFieldOf("judged_day", Fortune.State.NEW.judgedDay()).forGetter(Fortune.State::judgedDay),
            ExtraCodecs.NON_NEGATIVE_INT.lenientOptionalFieldOf("hard_days", 0).forGetter(Fortune.State::hardDays),
            Codec.LONG.lenientOptionalFieldOf("founded", Fortune.NEVER).forGetter(Fortune.State::founded)
    ).apply(instance, Fortune.State::new));

    public static final Codec<Life.State> LIFE = RecordCodecBuilder.create(instance -> instance.group(
            ExtraCodecs.NON_NEGATIVE_INT.lenientOptionalFieldOf("hunger_days", 0).forGetter(Life.State::hungerDays),
            ExtraCodecs.NON_NEGATIVE_INT.lenientOptionalFieldOf("empty_days", 0).forGetter(Life.State::emptyDays),
            CHRONICLE_ENTRY.listOf().lenientOptionalFieldOf("chronicle", List.of()).forGetter(Life.State::chronicle),
            LONG_BY_ID.lenientOptionalFieldOf("ready_since", new java.util.TreeMap<>()).forGetter(Life.State::readySince),
            INCIDENT.listOf().lenientOptionalFieldOf("incidents", List.of()).forGetter(Life.State::incidents),
            FORTUNE.lenientOptionalFieldOf("fortune", Fortune.State.NEW).forGetter(Life.State::fortune)
    ).apply(instance, Life.State::new));

    private static final Codec<InhabitantId> INHABITANT_ID = UUIDUtil.CODEC.xmap(InhabitantId::new, InhabitantId::value);

    private static final Codec<Inhabitant.State> INHABITANT_STATE = Codec.STRING.comapFlatMap(
            raw -> Arrays.stream(Inhabitant.State.values()).filter(state -> state.name().equalsIgnoreCase(raw)).findFirst()
                    .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "unknown inhabitant state: " + raw)),
            state -> state.name().toLowerCase(Locale.ROOT));

    public static final Codec<Inhabitant> INHABITANT = RecordCodecBuilder.create(instance -> instance.group(
            INHABITANT_ID.fieldOf("id").forGetter(Inhabitant::id),
            Codec.STRING.fieldOf("given").forGetter(Inhabitant::given),
            Codec.STRING.fieldOf("family").forGetter(Inhabitant::family),
            INHABITANT_ID.listOf().lenientOptionalFieldOf("parents", List.of()).forGetter(Inhabitant::parents),
            INHABITANT_ID.lenientOptionalFieldOf("spouse").forGetter(Inhabitant::spouse),
            Codec.LONG.fieldOf("born").forGetter(Inhabitant::born),
            INHABITANT_STATE.lenientOptionalFieldOf("state", Inhabitant.State.LIVING).forGetter(Inhabitant::state),
            Codec.LONG.lenientOptionalFieldOf("since", 0L).forGetter(Inhabitant::since),
            UUIDUtil.CODEC.lenientOptionalFieldOf("body").forGetter(Inhabitant::body),
            RESOURCE_ID.lenientOptionalFieldOf("office").forGetter(Inhabitant::office),
            RESOURCE_ID.lenientOptionalFieldOf("trade").forGetter(Inhabitant::trade)
    ).apply(instance, Inhabitant::new));

    /** A kind of marriage by its name; an unknown one (a newer save) reads as noble. */
    public static final Codec<Wedding.Kind> WEDDING_KIND = Codec.STRING.xmap(
            raw -> Arrays.stream(Wedding.Kind.values()).filter(kind -> kind.name().equalsIgnoreCase(raw)).findFirst()
                    .orElse(Wedding.Kind.NOBLE),
            Wedding.Kind::key);

    public static final Codec<Wedding> WEDDING = RecordCodecBuilder.create(instance -> instance.group(
            INHABITANT_ID.fieldOf("first").forGetter(Wedding::first),
            Codec.STRING.lenientOptionalFieldOf("first_name", "").forGetter(Wedding::firstName),
            INHABITANT_ID.fieldOf("second").forGetter(Wedding::second),
            Codec.STRING.lenientOptionalFieldOf("second_name", "").forGetter(Wedding::secondName),
            WEDDING_KIND.lenientOptionalFieldOf("kind", Wedding.Kind.NOBLE).forGetter(Wedding::kind),
            Codec.LONG.lenientOptionalFieldOf("day", 0L).forGetter(Wedding::day),
            Codec.INT.lenientOptionalFieldOf("affection", 0).forGetter(Wedding::affection),
            Codec.BOOL.lenientOptionalFieldOf("outsider", false).forGetter(Wedding::outsider),
            Codec.LONG.lenientOptionalFieldOf("ended", -1L).forGetter(Wedding::ended),
            Codec.STRING.lenientOptionalFieldOf("abroad", "").forGetter(Wedding::abroad)
    ).apply(instance, Wedding::new));

    /** A census saved before the register of marriages has an empty one. */
    public static final Codec<Census.State> CENSUS = RecordCodecBuilder.create(instance -> instance.group(
            INHABITANT.listOf().lenientOptionalFieldOf("people", List.of()).forGetter(Census.State::people),
            Codec.LONG.lenientOptionalFieldOf("serial", 0L).forGetter(Census.State::serial),
            LenientCodecs.skipping(WEDDING, "wedding").lenientOptionalFieldOf("weddings", List.of()).forGetter(Census.State::weddings)
    ).apply(instance, Census.State::new));

    /** Every field but the level and the census: a record codec takes sixteen fields at most. */
    private static final MapCodec<VillageSnapshot> SNAPSHOT_FIELDS = RecordCodecBuilder.mapCodec(instance -> instance.group(
            VILLAGE_ID.fieldOf("id").forGetter(VillageSnapshot::id),
            Codec.STRING.fieldOf("name").forGetter(VillageSnapshot::name),
            SITE.lenientOptionalFieldOf("site", LEGACY_SITE).forGetter(VillageSnapshot::site),
            Codec.INT.fieldOf("population").forGetter(VillageSnapshot::population),
            Codec.INT.lenientOptionalFieldOf("homes", 0).forGetter(VillageSnapshot::homes),
            STOCK.lenientOptionalFieldOf("stock", sorted(Map.of())).forGetter(VillageSnapshot::stock),
            WORKFORCE.lenientOptionalFieldOf("workforce", sorted(Map.of())).forGetter(VillageSnapshot::workforce),
            JOB_MODIFIERS.lenientOptionalFieldOf("job_modifiers", sorted(Map.of())).forGetter(VillageSnapshot::jobModifiers),
            LONG_BY_ID.lenientOptionalFieldOf("rules_last_fired", sorted(Map.of()))
                    .forGetter(VillageSnapshot::rulesLastFired),
            LONG_BY_ID.lenientOptionalFieldOf("work_delivered", sorted(Map.of()))
                    .forGetter(VillageSnapshot::workDelivered),
            STOREHOUSE.lenientOptionalFieldOf("storehouse").forGetter(VillageSnapshot::storehouse),
            LOT.listOf().lenientOptionalFieldOf("lots", List.of()).forGetter(VillageSnapshot::lots),
            CONSTRUCTION.lenientOptionalFieldOf("construction").forGetter(VillageSnapshot::construction),
            LIFE.lenientOptionalFieldOf("life", Life.State.NEW).forGetter(VillageSnapshot::life),
            Codec.LONG.fieldOf("random_state").forGetter(VillageSnapshot::randomState),
            Codec.LONG.fieldOf("simulated_until").forGetter(VillageSnapshot::simulatedUntil)
    ).apply(instance, VillageSnapshot::new));

    /**
     * A village saved before villages had a level is a hamlet, and rises at its next look at itself;
     * one saved before the census has its people named when it is restored; one saved before villages
 * did works side by side does one.
     */
    public static final Codec<VillageSnapshot> SNAPSHOT = Codec.mapPair(Codec.mapPair(Codec.mapPair(SNAPSHOT_FIELDS,
                                    ExtraCodecs.POSITIVE_INT.lenientOptionalFieldOf("level", VillageLevel.HAMLET)),
                            CENSUS.lenientOptionalFieldOf("census", Census.State.EMPTY)),
                    CONSTRUCTION.listOf().lenientOptionalFieldOf("parallel_works", List.of()))
            .xmap(read -> read.getFirst().getFirst().getFirst().withLevel(read.getFirst().getFirst().getSecond())
                            .withCensus(read.getFirst().getSecond()).withParallelWorks(read.getSecond()),
                    snapshot -> Pair.of(Pair.of(Pair.of(snapshot, snapshot.level()), snapshot.census()), snapshot.parallelWorks()))
            .codec();

    private VillageCodecs() {
    }

    private static DataResult<ResourceId> parseResourceId(String raw) {
        try {
            return DataResult.success(ResourceId.parse(raw));
        } catch (IllegalArgumentException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static DataResult<Landscape> parseLandscape(String raw) {
        return Arrays.stream(Landscape.values())
                .filter(landscape -> landscape.name().equalsIgnoreCase(raw))
                .findFirst()
                .map(DataResult::success)
                .orElseGet(() -> DataResult.error(() -> "unknown landscape: " + raw));
    }

    private static <V> NavigableMap<ResourceId, V> sorted(Map<ResourceId, V> map) {
        return new TreeMap<>(map);
    }
}
