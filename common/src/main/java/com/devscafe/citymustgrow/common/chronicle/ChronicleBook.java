package com.devscafe.citymustgrow.common.chronicle;

import com.devscafe.citymustgrow.core.chronicle.Arg;
import com.devscafe.citymustgrow.core.chronicle.DayComposer;
import com.devscafe.citymustgrow.core.chronicle.DayLedger;
import com.devscafe.citymustgrow.core.chronicle.Page;
import com.devscafe.citymustgrow.core.chronicle.Phrase;
import com.devscafe.citymustgrow.core.chronicle.Tone;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.ChroniclePage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.server.level.ServerLevel;

/**
 * The village's chronicle told in prose for its book: each day it saw ({@link ChronicleSavedData})
 * or wrote of ({@link Chronicle}), composed by the {@link DayComposer} in the voice of how it fared
 * that day, the latest {@link ChroniclePage#MAX_PAGES} pages.
 */
public final class ChronicleBook {

    private ChronicleBook() {
    }

    /** The pages of {@code village}, oldest first; {@code condition} is how it fares now (a day not looked at reads in it). */
    public static List<ChroniclePage> pages(ServerLevel level, Village village, String condition) {
        return pages(ChronicleSavedData.of(level).days(village.id()), village, condition);
    }

    static List<ChroniclePage> pages(List<DayLedger> seen, Village village, String condition) {
        var ledgers = new TreeMap<Long, DayLedger>();
        seen.forEach(day -> ledgers.put(day.day(), day));
        var entries = new TreeMap<Long, List<Chronicle.Entry>>();
        village.life().chronicle().entries().forEach(entry -> entries.computeIfAbsent(entry.day(), day -> new ArrayList<>()).add(entry));
        var numbers = new TreeSet<Long>(ledgers.keySet());
        numbers.addAll(entries.keySet());
        var now = Tone.of(condition, village.population());
        var days = numbers.stream().map(number -> {
            var ledger = Optional.ofNullable(ledgers.get(number));
            var tone = ledger.filter(kept -> kept.population() >= 0)
                    .map(kept -> Tone.of(kept.condition(), kept.population())).orElse(now);
            return new DayComposer.Day(number, ledger, entries.getOrDefault(number, List.of()), tone);
        }).toList();
        var pages = DayComposer.compose(seed(village), days);
        return pages.subList(Math.max(0, pages.size() - ChroniclePage.MAX_PAGES), pages.size()).stream()
                .map(ChronicleBook::wire).toList();
    }

    /** The village's own seed for its wording: the same village always reads the same. */
    static long seed(Village village) {
        var id = village.id().value();
        return id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 17);
    }

    private static final Map<Arg.Kind, ChroniclePage.Arg.Kind> KINDS = Map.of(
            Arg.Kind.NUMBER, ChroniclePage.Arg.Kind.NUMBER, Arg.Kind.NAMES, ChroniclePage.Arg.Kind.NAMES,
            Arg.Kind.FOES, ChroniclePage.Arg.Kind.FOES, Arg.Kind.LEVEL, ChroniclePage.Arg.Kind.LEVEL,
            Arg.Kind.CAUSE, ChroniclePage.Arg.Kind.CAUSE);

    /** A page as it goes on the wire. */
    public static ChroniclePage wire(Page page) {
        return new ChroniclePage(page.from(), page.to(), page.tone().key(), page.phrases().stream().map(ChronicleBook::wire).toList());
    }

    private static ChroniclePage.Phrase wire(Phrase phrase) {
        return new ChroniclePage.Phrase(phrase.key(), phrase.args().stream()
                .map(arg -> new ChroniclePage.Arg(KINDS.get(arg.kind()), arg.words(), arg.numbers())).toList());
    }
}
