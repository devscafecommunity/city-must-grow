package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.client.village.ChronicleProse;
import com.devscafe.citymustgrow.client.village.VillageBookScreen;
import com.devscafe.citymustgrow.common.chronicle.ChronicleBook;
import com.devscafe.citymustgrow.core.chronicle.DayComposer;
import com.devscafe.citymustgrow.core.chronicle.DayLedger;
import com.devscafe.citymustgrow.core.chronicle.Fallen;
import com.devscafe.citymustgrow.core.chronicle.Sky;
import com.devscafe.citymustgrow.core.chronicle.Tone;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.protocol.ChroniclePage;
import com.devscafe.citymustgrow.protocol.VillageBook;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * Decision {@code lore-e-cronicas.md}: the village book's chronicle tells its days in prose, in the
 * player's language. A town's last week, composed by the core as the server would: quiet days
 * folded, settlers and a birth, a terrible night with the fallen named, the fall to a lower level,
 * hard times. Read in English and in Portuguese.
 */
final class ChronicleClientTests {

    private ChronicleClientTests() {
    }

    static void run(ClientGameTestContext context) {
        var book = new VillageBook("Pedra Alta", 27, 4, 6, 22, 14, 20, 30, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), "", 0, new VillageBook.Defense(2, 0, false, 0, 1, true), List.of(), 0, List.of())
                .withDays(pages());
        // The book as it was the morning after the terrible night: that page on top.
        var night = book.withDays(book.days().subList(0, 3));
        try {
            read(context, book, "en_us", "chronicle_days_en", "Day 25:");
            read(context, night, "en_us", "chronicle_night_en", "Day 23:");
            read(context, book, "pt_pt", "chronicle_days_pt", "Dia 25:");
            read(context, night, "pt_pt", "chronicle_night_pt", "Dia 23:");
        } finally {
            language(context, "en_us");
        }
    }

    private static void read(ClientGameTestContext context, VillageBook book, String locale, String shot, String heading) {
        language(context, locale);
        context.setScreen(() -> new VillageBookScreen(book));
        context.waitTicks(2);
        context.runOnClient(client -> ((VillageBookScreen) client.screen).show(VillageBookScreen.Tab.CHRONICLE));
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(3);
        context.takeScreenshot(shot);
        var words = context.computeOnClient(client -> book.days().stream()
                .map(page -> ChronicleProse.heading(ChronicleProse.Words.game(), page) + " "
                        + ChronicleProse.text(ChronicleProse.Words.game(), page))
                .toList());
        context.setScreen(() -> null);
        if (words.stream().noneMatch(text -> text.startsWith(heading)) || words.stream().anyMatch(text -> text.contains("citymustgrow."))) {
            throw new AssertionError("the chronicle should read in " + locale + ", got " + words);
        }
    }

    private static void language(ClientGameTestContext context, String locale) {
        boolean changed = context.computeOnClient(client -> {
            if (client.getLanguageManager().getSelected().equals(locale)) {
                return false;
            }
            client.getLanguageManager().setSelected(locale);
            client.options.languageCode = locale;
            client.reloadResourcePacks();
            return true;
        });
        if (changed) {
            context.waitTicks(5);
            context.waitFor(client -> client.getOverlay() == null, 600);
        }
    }

    /** The town's last week, as its book would have it. */
    static List<ChroniclePage> pages() {
        var days = new ArrayList<DayComposer.Day>();
        for (long day = 18; day <= 20; day++) {
            days.add(seen(DayLedger.of(day).under(Sky.CLEAR).faring("flourishing", 20), Tone.THRIVING));
        }
        days.add(seen(DayLedger.of(21).under(Sky.RAIN).faring("flourishing", 20), Tone.THRIVING,
                new Chronicle.Entry(21, "settlers_arrived", 3), new Chronicle.Entry(21, "born", 1)));
        days.add(seen(DayLedger.of(22).under(Sky.CLEAR).sighted("minecraft:zombie", 9, true).sighted("minecraft:skeleton", 3, true)
                .repelled(5).fell(new Fallen("Rui Lobo", true, "minecraft:zombie")).fell(new Fallen("Ana Lobo", true, "minecraft:zombie"))
                .fell(new Fallen("Tomé Sá", false, "minecraft:skeleton")).fell(new Fallen("Inês Sá", false, "minecraft:skeleton"))
                .faring("stable", 16), Tone.STEADY, new Chronicle.Entry(22, "died", 5)));
        days.add(seen(DayLedger.of(23).under(Sky.CLEAR).faring("declining", 15), Tone.STRUGGLING,
                new Chronicle.Entry(23, "level_down", 4)));
        days.add(seen(DayLedger.of(24).under(Sky.THUNDER).faring("declining", 14), Tone.STRUGGLING,
                new Chronicle.Entry(24, "hard_times_begin", 14), new Chronicle.Entry(24, "left_hard_times", 2)));
        for (long day = 25; day <= 26; day++) {
            days.add(seen(DayLedger.of(day).under(Sky.RAIN).faring("declining", 14), Tone.STRUGGLING));
        }
        return DayComposer.compose(23, days).stream().map(ChronicleBook::wire).toList();
    }

    private static DayComposer.Day seen(DayLedger ledger, Tone tone, Chronicle.Entry... entries) {
        return new DayComposer.Day(ledger.day(), Optional.of(ledger), List.of(entries), tone);
    }
}
