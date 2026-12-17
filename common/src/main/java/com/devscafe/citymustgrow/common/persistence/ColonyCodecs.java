package com.devscafe.citymustgrow.common.persistence;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.colony.ColonyBook;
import com.devscafe.citymustgrow.core.colony.Expedition;
import com.devscafe.citymustgrow.core.colony.Settled;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.colony.Lineage;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The colonization state (R2.17) in the network's file: lists of small records, each read entry by
 * entry so one bad entry never costs the rest.
 */
final class ColonyCodecs {

    private record Line(VillageId village, VillageId root, int generation, Optional<VillageId> parent) {
    }

    private record Proc(VillageId village, long startedDay, int next, Optional<ColonyBook.Site> best, boolean done) {
    }

    private record Rest(VillageId village, long day) {
    }

    private static final Codec<ColonyBook.Site> SITE = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.POSITION.fieldOf("center").forGetter(ColonyBook.Site::center),
            VillageCodecs.LANDSCAPE.fieldOf("landscape").forGetter(ColonyBook.Site::landscape),
            Codec.INT.fieldOf("score").forGetter(ColonyBook.Site::score)
    ).apply(instance, ColonyBook.Site::new));

    private static final Codec<Line> LINE = RecordCodecBuilder.<Line>create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Line::village),
            VillageCodecs.VILLAGE_ID.fieldOf("root").forGetter(Line::root),
            Codec.INT.fieldOf("generation").forGetter(Line::generation),
            VillageCodecs.VILLAGE_ID.optionalFieldOf("parent").forGetter(Line::parent)
    ).apply(instance, Line::new)).validate(line -> line.generation() >= 0 && (line.generation() == 0) == line.parent().isEmpty()
            ? com.mojang.serialization.DataResult.success(line)
            : com.mojang.serialization.DataResult.error(() -> "only a root has generation 0 and no parent"));

    private static final Codec<Proc> PROC = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Proc::village),
            Codec.LONG.fieldOf("started_day").forGetter(Proc::startedDay),
            Codec.INT.fieldOf("next").forGetter(Proc::next),
            SITE.optionalFieldOf("best").forGetter(Proc::best),
            Codec.BOOL.fieldOf("done").forGetter(Proc::done)
    ).apply(instance, Proc::new));

    private record Trip(VillageId origin, ColonyBook.Site site, int people, int llamas, Map<ResourceId, Long> kit,
                        long departureDay, long arrivalDay) {
    }

    private record Rejects(VillageId origin, List<Position> sites) {
    }

    private static final Codec<Trip> TRIP = RecordCodecBuilder.<Trip>create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("origin").forGetter(Trip::origin),
            SITE.fieldOf("site").forGetter(Trip::site),
            Codec.INT.fieldOf("people").forGetter(Trip::people),
            Codec.INT.fieldOf("llamas").forGetter(Trip::llamas),
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID, Codec.LONG).fieldOf("kit").forGetter(Trip::kit),
            Codec.LONG.fieldOf("departure_day").forGetter(Trip::departureDay),
            Codec.LONG.fieldOf("arrival_day").forGetter(Trip::arrivalDay)
    ).apply(instance, Trip::new)).validate(trip -> trip.people() >= 1 && trip.arrivalDay() > trip.departureDay()
            ? com.mojang.serialization.DataResult.success(trip)
            : com.mojang.serialization.DataResult.error(() -> "an expedition has people and takes at least a day"));

    private static final Codec<Settled> SETTLED = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Settled::village),
            VillageCodecs.VILLAGE_ID.fieldOf("origin").forGetter(Settled::origin),
            Codec.LONG.optionalFieldOf("failing_since").forGetter(colony -> colony.failingSince().isPresent()
                    ? Optional.of(colony.failingSince().getAsLong()) : Optional.empty())
    ).apply(instance, (village, origin, since) -> new Settled(village, origin,
            since.map(java.util.OptionalLong::of).orElse(java.util.OptionalLong.empty()))));

    private static final Codec<Rejects> REJECTS = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("origin").forGetter(Rejects::origin),
            VillageCodecs.POSITION.listOf().fieldOf("sites").forGetter(Rejects::sites)
    ).apply(instance, Rejects::new));

    private static final Codec<Rest> REST = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Rest::village),
            Codec.LONG.fieldOf("day").forGetter(Rest::day)
    ).apply(instance, Rest::new));

    /** The capital of the line rooted at {@code root}. */
    private record Crown(VillageId root, VillageId capital) {
    }

    private static final Codec<Crown> CROWN = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("root").forGetter(Crown::root),
            VillageCodecs.VILLAGE_ID.fieldOf("capital").forGetter(Crown::capital)
    ).apply(instance, Crown::new));

    static final Codec<ColonyBook.State> STATE = RecordCodecBuilder.create(instance -> instance.group(
            LenientCodecs.skipping(LINE, "lineage").fieldOf("lineages").forGetter(ColonyCodecs::lines),
            LenientCodecs.skipping(VillageCodecs.VILLAGE_ID, "contacted line").fieldOf("contacted")
                    .forGetter(state -> state.contacted().stream().toList()),
            LenientCodecs.skipping(PROC, "colonization process").fieldOf("processes").forGetter(ColonyCodecs::procs),
            LenientCodecs.skipping(REST, "search day").fieldOf("last_search").forGetter(ColonyCodecs::rests),
            LenientCodecs.skipping(TRIP, "expedition").optionalFieldOf("expeditions", java.util.List.of())
                    .forGetter(ColonyCodecs::trips),
            LenientCodecs.skipping(SETTLED, "colony waiting to be built").optionalFieldOf("settled", java.util.List.of())
                    .forGetter(state -> state.settled().values().stream().toList()),
            LenientCodecs.skipping(REJECTS, "rejected sites").optionalFieldOf("rejected", java.util.List.of())
                    .forGetter(ColonyCodecs::rejects),
            LenientCodecs.skipping(REST, "founding day").optionalFieldOf("founded", java.util.List.of())
                    .forGetter(state -> state.founded().entrySet().stream().map(e -> new Rest(e.getKey(), e.getValue())).toList()),
            LenientCodecs.skipping(REST, "support agreement").optionalFieldOf("support", java.util.List.of())
                    .forGetter(state -> state.support().entrySet().stream().map(e -> new Rest(e.getKey(), e.getValue())).toList()),
            LenientCodecs.skipping(CROWN, "capital").optionalFieldOf("capitals", java.util.List.of())
                    .forGetter(state -> state.capitals().entrySet().stream().map(e -> new Crown(e.getKey(), e.getValue())).toList())
    ).apply(instance, ColonyCodecs::decode));

    private ColonyCodecs() {
    }

    private static ColonyBook.State decode(java.util.List<Line> lines, java.util.List<VillageId> contacted,
                                           java.util.List<Proc> procs, java.util.List<Rest> rests,
                                           java.util.List<Trip> trips, java.util.List<Settled> waiting,
                                           java.util.List<Rejects> rejects, java.util.List<Rest> founding, java.util.List<Rest> supporting,
                                           java.util.List<Crown> crowns) {
        var lineages = new TreeMap<VillageId, Lineage>();
        lines.forEach(line -> lineages.put(line.village(), new Lineage(line.root(), line.generation(), line.parent())));
        var processes = new TreeMap<VillageId, ColonyBook.Process>();
        procs.forEach(proc -> processes.put(proc.village(),
                new ColonyBook.Process(proc.startedDay(), proc.next(), proc.best(), proc.done())));
        var last = new TreeMap<VillageId, Long>();
        rests.forEach(rest -> last.put(rest.village(), rest.day()));
        var expeditions = new TreeMap<VillageId, Expedition>();
        trips.forEach(trip -> expeditions.put(trip.origin(), new Expedition(trip.origin(), trip.site(), trip.people(),
                trip.llamas(), new TreeMap<>(trip.kit()), trip.departureDay(), trip.arrivalDay())));
        var settled = new TreeMap<VillageId, Settled>();
        waiting.forEach(colony -> settled.put(colony.village(), colony));
        var rejected = new TreeMap<VillageId, java.util.List<Position>>();
        rejects.forEach(entry -> rejected.put(entry.origin(), entry.sites()));
        var founded = new TreeMap<VillageId, Long>();
        founding.forEach(rest -> founded.put(rest.village(), rest.day()));
        var support = new TreeMap<VillageId, Long>();
        supporting.forEach(rest -> support.put(rest.village(), rest.day()));
        var capitals = new TreeMap<VillageId, VillageId>();
        crowns.forEach(crown -> capitals.put(crown.root(), crown.capital()));
        return new ColonyBook.State(lineages, new TreeSet<>(contacted), processes, last, expeditions, settled, rejected, founded,
                support, capitals);
    }

    private static java.util.List<Line> lines(ColonyBook.State state) {
        return state.lineages().entrySet().stream().map(entry -> new Line(entry.getKey(), entry.getValue().root(),
                entry.getValue().generation(), entry.getValue().parent())).toList();
    }

    private static java.util.List<Proc> procs(ColonyBook.State state) {
        return state.processes().entrySet().stream().map(entry -> new Proc(entry.getKey(),
                entry.getValue().startedDay(), entry.getValue().next(), entry.getValue().best(),
                entry.getValue().done())).toList();
    }

    private static java.util.List<Trip> trips(ColonyBook.State state) {
        return state.expeditions().values().stream().map(trip -> new Trip(trip.origin(), trip.site(), trip.people(),
                trip.llamas(), trip.kit(), trip.departureDay(), trip.arrivalDay())).toList();
    }

    private static java.util.List<Rejects> rejects(ColonyBook.State state) {
        return state.rejected().entrySet().stream().map(entry -> new Rejects(entry.getKey(), entry.getValue())).toList();
    }

    private static java.util.List<Rest> rests(ColonyBook.State state) {
        return state.lastSearch().entrySet().stream().map(entry -> new Rest(entry.getKey(), entry.getValue())).toList();
    }
}
