package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.client.reading.QuoteScreen;
import com.devscafe.citymustgrow.client.sheet.SheetScreen;
import com.devscafe.citymustgrow.common.reading.BookComponents;
import com.devscafe.citymustgrow.common.reading.Books;
import com.devscafe.citymustgrow.common.reading.Readings;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import com.devscafe.citymustgrow.core.reading.Book;
import com.devscafe.citymustgrow.core.reading.ReadingLog;
import com.devscafe.citymustgrow.fabric.CityMustGrowFabricClient;
import com.devscafe.citymustgrow.protocol.ReadingView;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/**
 * Skill books in the real client (decision livros §7): a book held and used as a player does is
 * begun, its bar fills as it is read (days sped up by the debug command); the sheet's reading tab
 * shows it, then away when it is put in the ender chest; read to the end and used, the book closes on
 * its quote, with the perk the pair had locked; the reading and perks tabs show what was learned.
 * Screenshots in {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand.
 */
final class ReadingClientTests {

    private static final int TIMEOUT_TICKS = 200;
    private static final String BOOK = "wealth_of_kingdoms";

    private ReadingClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        server.runCommand("time set noon");
        server.runOnServer(minecraft -> {
            var shipped = Books.get(BOOK).orElseThrow(() -> new AssertionError("the shipped " + BOOK + " should be loaded"));
            // Sure to unlock, for the picture; otherwise the shipped book as it is.
            Books.put(new Book(shipped.id(), shipped.skill(), shipped.xp(), 100, shipped.readingTicks(), shipped.rarity(), shipped.price(),
                    shipped.title(), shipped.author(), shipped.quote()));
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var xp = new EnumMap<Skill, Long>(Skill.class);
            xp.put(Skill.TRADE, XpCurve.threshold(3) * 100);
            xp.put(Skill.COMBAT, XpCurve.threshold(4) * 100);
            Sheets.data(player.level()).put(player.getUUID(), new Sheet(xp, List.of(), Map.of()).take(PerkTree.DEFAULT, "haggler").sheet());
            Readings.data(player.level()).put(player.getUUID(), new ReadingLog(Optional.empty(),
                    List.of("scroll_of_five_stones", "the_quiet_bowstring"), List.of(), 0));
        });
        server.runCommand("item replace entity @a weapon.mainhand with citymustgrow:skill_book[citymustgrow:book=\"" + BOOK + "\"]");
        server.runCommand("item replace entity @a hotbar.1 with citymustgrow:identity_tag");
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 -90");
        context.waitTicks(30);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(client -> client.player.getMainHandItem().has(BookComponents.bookmark()), TIMEOUT_TICKS);
        server.runCommand("execute as @a run citymustgrow debug book read 30000");
        context.waitFor(client -> client.player.getMainHandItem().getOrDefault(BookComponents.bookmark(),
                new com.devscafe.citymustgrow.core.reading.Bookmark(client.player.getUUID(), 0, 0, 1)).read() >= 30_000, TIMEOUT_TICKS);
        // Used again, it tells how far on the action bar (the chat of the earlier steps cleared, not to cover it).
        context.runOnClient(client -> client.gui.getChat().clearMessages(false));
        context.getInput().pressKey(options -> options.keyUse);
        context.waitTicks(10);
        context.takeScreenshot("book_reading_progress");

        openReadingTab(context);
        context.takeScreenshot("sheet_reading_tab");
        var underWay = context.computeOnClient(client -> com.devscafe.citymustgrow.client.reading.ReadingNotes.latest());
        if (underWay.current().map(current -> current.where() != ReadingView.Where.WITH_YOU).orElse(true)) {
            throw new AssertionError("the book under way should show with the player: " + underWay);
        }
        context.setScreen(() -> null);

        // Put away in the ender chest: reading waits, the bookmark stays in the book.
        server.runCommand("item replace entity @p enderchest.0 from entity @p weapon.mainhand");
        server.runCommand("item replace entity @a weapon.mainhand with air");
        context.waitTicks(5);
        openReadingTab(context);
        context.takeScreenshot("sheet_reading_book_away");
        var away = context.computeOnClient(client -> com.devscafe.citymustgrow.client.reading.ReadingNotes.latest());
        if (away.current().map(current -> current.where() != ReadingView.Where.AWAY).orElse(true)) {
            throw new AssertionError("the book put away should show away: " + away);
        }
        context.setScreen(() -> null);
        server.runCommand("item replace entity @p weapon.mainhand from entity @p enderchest.0");
        server.runCommand("item replace entity @a enderchest.0 with air");
        context.waitTicks(5);
        server.runCommand("execute as @a run citymustgrow debug book read 100000");
        context.waitTicks(5);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(client -> client.screen instanceof QuoteScreen, TIMEOUT_TICKS);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(3);
        context.takeScreenshot("book_quote");
        var quote = context.computeOnClient(client -> ((QuoteScreen) client.screen).quote());
        if (!quote.perk().equals("eye_for_business") || quote.again() || quote.xp() <= 0) {
            throw new AssertionError("the book should teach trade and unlock Eye for Business: " + quote);
        }
        context.setScreen(() -> null);

        openReadingTab(context);
        context.takeScreenshot("sheet_reading_after");
        context.runOnClient(client -> {
            var screen = (SheetScreen) client.screen;
            screen.show(SheetScreen.Tab.PERKS);
            screen.pickSkill(4);
            screen.pickPerk("eye_for_business");
        });
        context.waitTicks(3);
        context.takeScreenshot("sheet_perk_from_a_book");
        context.setScreen(() -> null);
        server.runCommand("clear @a");
    }

    /** Opens the sheet as the identity tag does, on its reading tab. */
    private static void openReadingTab(ClientGameTestContext context) {
        context.runOnClient(client -> CityMustGrowFabricClient.client().openSheet());
        context.waitFor(client -> client.screen instanceof SheetScreen, TIMEOUT_TICKS);
        context.runOnClient(client -> ((SheetScreen) client.screen).show(SheetScreen.Tab.READING));
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(3);
    }
}
