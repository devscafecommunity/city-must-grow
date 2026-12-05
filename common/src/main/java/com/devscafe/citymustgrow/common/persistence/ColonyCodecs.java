package com.devscafe.citymustgrow.common.persistence;

import com.devscafe.citymustgrow.core.colony.ColonyBook;
import com.devscafe.citymustgrow.core.colony.Lineage;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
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

    private static final Codec<Rest> REST = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Rest::village),
            Codec.LONG.fieldOf("day").forGetter(Rest::day)
    ).apply(instance, Rest::new));

    static final Codec<ColonyBook.State> STATE = RecordCodecBuilder.create(instance -> instance.group(
            LenientCodecs.skipping(LINE, "lineage").fieldOf("lineages").forGetter(ColonyCodecs::lines),
            LenientCodecs.skipping(VillageCodecs.VILLAGE_ID, "contacted line").fieldOf("contacted")
                    .forGetter(state -> state.contacted().stream().toList()),
            LenientCodecs.skipping(PROC, "colonization process").fieldOf("processes").forGetter(ColonyCodecs::procs),
            LenientCodecs.skipping(REST, "search day").fieldOf("last_search").forGetter(ColonyCodecs::rests)
    ).apply(instance, ColonyCodecs::decode));

    private ColonyCodecs() {
    }

    private static ColonyBook.State decode(java.util.List<Line> lines, java.util.List<VillageId> contacted,
                                           java.util.List<Proc> procs, java.util.List<Rest> rests) {
        var lineages = new TreeMap<VillageId, Lineage>();
        lines.forEach(line -> lineages.put(line.village(), new Lineage(line.root(), line.generation(), line.parent())));
        var processes = new TreeMap<VillageId, ColonyBook.Process>();
        procs.forEach(proc -> processes.put(proc.village(),
                new ColonyBook.Process(proc.startedDay(), proc.next(), proc.best(), proc.done())));
        var last = new TreeMap<VillageId, Long>();
        rests.forEach(rest -> last.put(rest.village(), rest.day()));
        return new ColonyBook.State(lineages, new TreeSet<>(contacted), processes, last);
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

    private static java.util.List<Rest> rests(ColonyBook.State state) {
        return state.lastSearch().entrySet().stream().map(entry -> new Rest(entry.getKey(), entry.getValue())).toList();
    }
}
