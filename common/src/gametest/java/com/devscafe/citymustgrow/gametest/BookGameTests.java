package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.reading.BookComponents;
import com.devscafe.citymustgrow.common.reading.BookStall;
import com.devscafe.citymustgrow.common.reading.Books;
import com.devscafe.citymustgrow.common.reading.Readings;
import com.devscafe.citymustgrow.common.reading.SkillBookItem;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.common.tavern.Stall;
import com.devscafe.citymustgrow.core.progression.Effect;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import com.devscafe.citymustgrow.core.reading.Book;
import com.devscafe.citymustgrow.core.reading.Bookmark;
import com.devscafe.citymustgrow.core.reading.Rarity;
import com.devscafe.citymustgrow.protocol.ReadingView;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

/**
 * Skill books in the world (decision livros): a book used is begun, read while its reader carries
 * it (through the item's own inventory tick), closed when every page is read, teaching its skill and
 * unlocking the perk the pair had locked; a book away from its reader waits with its bookmark, and
 * anyone else who opens it starts over; the shipped books load, the bookseller's stock gives them
 * dressed, the debug command hands one out and the switch stops them all.
 */
final class BookGameTests {

    /** A book sure to unlock: the roll is not what these tests look at. */
    private static final Book SURE = Book.of("gametest_sure_ledger", Skill.TRADE, 300, 100, 1, Rarity.COMMON, 8);

    private BookGameTests() {
    }

    /** {@code player} with trade at level 2 and Haggler taken: Eye for Business is locked by the pair. */
    private static Sheet haggler(GameTestHelper helper, ServerPlayer player) {
        var sheet = new Sheet(Map.of(Skill.TRADE, XpCurve.threshold(2) * 100), List.of(), Map.of())
                .take(PerkTree.DEFAULT, "haggler").sheet();
        Sheets.data(helper.getLevel()).put(player.getUUID(), sheet);
        return sheet;
    }

    private static Bookmark mark(GameTestHelper helper, ItemStack stack) {
        var mark = stack.get(BookComponents.bookmark());
        helper.assertTrue(mark != null, "the book should hold a bookmark");
        return mark;
    }

    /** The copy of book {@code id} in {@code player}'s inventory. */
    private static ItemStack book(GameTestHelper helper, ServerPlayer player, String id) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (Readings.book(stack).map(found -> found.id().equals(id)).orElse(false)) {
                return stack;
            }
        }
        throw helper.assertionException(net.minecraft.network.chat.Component.literal(player.getName().getString() + " should carry " + id));
    }

    private static void leave(GameTestHelper helper, ServerPlayer... players) {
        for (var player : players) {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    static void aBookIsReadOverDaysTeachesItsSkillAndUnlocksTheLockedPerk(GameTestHelper helper) {
        Books.put(SURE);
        var level = helper.getLevel();
        var player = GameTestSupport.connectPlayer(helper, "Leitora");
        haggler(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, Readings.stack(SURE));
        var book = player.getMainHandItem();
        book.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(mark(helper, book).equals(new Bookmark(player.getUUID(), 1, 0, 24_000)),
                "using a new book begins it with the reader's bookmark: " + book.get(BookComponents.bookmark()));
        helper.assertTrue(Readings.of(level, player.getUUID()).current().isPresent(), "the book is the reader's under way");
        helper.startSequence()
                // Carried, it is read through the item's own inventory tick, once a second.
                .thenWaitUntil(() -> {
                    player.getInventory().tick();
                    helper.assertTrue(mark(helper, player.getMainHandItem()).read() >= Readings.STEP,
                            "a carried book is read with the game's time");
                })
                .thenExecute(() -> {
                    var held = player.getMainHandItem();
                    int before = mark(helper, held).read();
                    helper.assertTrue(before < 24_000, "a second is not a day");
                    helper.assertTrue(Readings.advance(player, 24_000 - before - Readings.STEP), "the book under way is carried");
                    helper.assertFalse(mark(helper, held).ready(), "one second short of a day it is not read yet");
                    held.use(level, player, InteractionHand.MAIN_HAND);
                    helper.assertTrue(held.has(BookComponents.bookmark()), "a book not read to the end is not closed");
                    helper.assertTrue(Sheets.of(level, player.getUUID()).xp(Skill.TRADE) == XpCurve.threshold(2),
                            "nothing is learned before the end");
                    Readings.advance(player, 10 * Readings.STEP);
                    helper.assertTrue(mark(helper, held).read() == 24_000, "reading stops at the last page");
                    helper.assertFalse(Readings.advance(player, Readings.STEP) && mark(helper, held).read() != 24_000,
                            "a book read to the end is read no further");
                    held.use(level, player, InteractionHand.MAIN_HAND);
                    helper.assertFalse(held.has(BookComponents.bookmark()), "a closed book keeps no bookmark");
                    var sheet = Sheets.of(level, player.getUUID());
                    helper.assertTrue(sheet.xp(Skill.TRADE) == XpCurve.threshold(2) + 300, "the book taught trade: " + sheet.xp(Skill.TRADE));
                    helper.assertTrue(sheet.perks().equals(List.of("haggler")), "the sheet keeps its own perks: " + sheet.perks());
                    var log = Readings.of(level, player.getUUID());
                    helper.assertTrue(log.read(SURE.id()) && log.current().isEmpty(), "the book is read and no longer under way");
                    helper.assertTrue(log.perks().equals(List.of("eye_for_business")), "the book unlocked the locked perk: " + log.perks());
                    helper.assertTrue(Sheets.modifier(level, player.getUUID(), Effect.XP_GAIN) == 25,
                            "the book's perk counts beside the sheet's");
                    helper.assertTrue(Sheets.modifier(level, player.getUUID(), Effect.PRICE) == 150, "and the chosen one still counts");
                    held.use(level, player, InteractionHand.MAIN_HAND);
                    helper.assertTrue(Sheets.of(level, player.getUUID()).xp(Skill.TRADE) == XpCurve.threshold(2) + 300,
                            "a book teaches nothing twice");
                    var view = Readings.view(player);
                    helper.assertTrue(view.read().size() == 1 && view.perks().equals(List.of("eye_for_business")),
                            "the sheet's reading tab shows the book read and its perk: " + view);
                    leave(helper, player);
                })
                .thenSucceed();
    }

    static void aBookAwayFromItsReaderWaitsAndWhoeverElseOpensItStartsOver(GameTestHelper helper) {
        var level = helper.getLevel();
        var book = Books.get("poor_ricardos_almanac").orElseThrow(() -> helper.assertionException(
                net.minecraft.network.chat.Component.literal("the shipped almanac should be loaded")));
        var reader = GameTestSupport.connectPlayer(helper, "Dona");
        var thief = GameTestSupport.connectPlayer(helper, "Gatuno");
        // The thief reads a book of his own: his first reading has the same number as the reader's.
        thief.setItemInHand(InteractionHand.OFF_HAND, Readings.stack(Books.get("the_quiet_bowstring").orElseThrow()));
        thief.getOffhandItem().use(level, thief, InteractionHand.OFF_HAND);
        reader.setItemInHand(InteractionHand.MAIN_HAND, Readings.stack(book));
        var stack = reader.getMainHandItem();
        stack.use(level, reader, InteractionHand.MAIN_HAND);
        Readings.advance(reader, 5_000);
        helper.assertTrue(Readings.VALUABLES.inProgress(reader, stack) && Readings.VALUABLES.worth(stack) == book.price(),
                "a book being read weighs as its reader's, at its price");
        // Stolen: taken from the reader into the thief's pack.
        var taken = stack.copy();
        reader.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        Readings.THEFT.stolen(reader, taken);
        thief.getInventory().add(taken);
        helper.assertFalse(Readings.advance(reader, 1_000), "a book away is not read");
        var view = Readings.view(reader);
        helper.assertTrue(view.current().map(current -> current.where() == ReadingView.Where.AWAY && current.read() == 5_000)
                .orElse(false), "the reader's tab shows the book away where its bookmark was: " + view);
        var carried = book(helper, thief, book.id());
        Readings.tick(thief, carried, 1_000);
        helper.assertTrue(mark(helper, carried).read() == 5_000 && mark(helper, carried).of(reader.getUUID()),
                "the bookmark in the book stays its reader's; nobody else reads on from it");
        carried.use(level, thief, InteractionHand.MAIN_HAND);
        helper.assertTrue(mark(helper, carried).of(thief.getUUID()) && mark(helper, carried).read() == 0,
                "whoever else opens it starts it over: " + carried.get(BookComponents.bookmark()));
        helper.assertTrue(Readings.of(level, reader.getUUID()).current().map(current -> current.read() == 5_000).orElse(false),
                "the reader still waits for the book where they were");
        // Dropped on the ground, the book keeps its bookmark.
        var dropped = thief.drop(carried.copy(), false);
        helper.assertTrue(dropped instanceof ItemEntity entity && mark(helper, entity.getItem()).of(thief.getUUID()),
                "a dropped book keeps its bookmark");
        if (dropped != null) {
            dropped.discard();
        }
        leave(helper, reader, thief);
        helper.succeed();
    }

    static void booksLoadTheStockGivesThemDressedAndTheSwitchStopsThem(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.assertTrue(Books.all().keySet().containsAll(List.of("mircilium_the_great", "wealth_of_kingdoms", "on_the_orator")),
                "the shipped books are loaded: " + Books.all().keySet());
        var player = GameTestSupport.connectPlayer(helper, "Livreiro");
        var table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,
                Identifier.fromNamespaceAndPath("citymustgrow", "books/bookseller_stock")));
        var stock = table.getRandomItems(new LootParams.Builder(level).create(LootContextParamSets.EMPTY));
        helper.assertTrue(stock.size() >= 2 && stock.size() <= 4, "the bookseller's stock gives two to four books: " + stock.size());
        for (var stack : stock) {
            helper.assertTrue(stack.is(SkillBookItem.get()) && Readings.book(stack).isPresent(), "each is a skill book in force: " + stack);
            Readings.tick(player, stack, Readings.STEP);
            var book = Readings.book(stack).orElseThrow();
            helper.assertTrue(stack.get(DataComponents.ITEM_NAME).equals(net.minecraft.network.chat.Component.translatable(book.title())),
                    "carried once, it is dressed with its title");
            helper.assertFalse(stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY).colors().isEmpty(),
                    "and its cover takes its skill's colour");
        }
        helper.assertTrue(GameTestSupport.execute(helper, "execute as Livreiro run citymustgrow debug book give mircilium_the_great") == 1,
                "the debug command gives the book");
        var given = book(helper, player, "mircilium_the_great");
        var before = Readings.enabledBy(on -> false);
        try {
            given.use(level, player, InteractionHand.MAIN_HAND);
            helper.assertFalse(given.has(BookComponents.bookmark()), "with the reading switch off no book is begun");
        } finally {
            Readings.enabledBy(before);
        }
        given.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(given.has(BookComponents.bookmark()), "switched on again, it is");
        var blank = new ItemStack(SkillBookItem.get());
        blank.set(BookComponents.book(), "a_book_no_pack_has");
        player.setItemInHand(InteractionHand.OFF_HAND, blank);
        player.getOffhandItem().use(level, player, InteractionHand.OFF_HAND);
        blank = player.getOffhandItem();
        helper.assertFalse(blank.has(BookComponents.bookmark()), "a book gone from the data packs reads blank");
        leave(helper, player);
        helper.succeed();
    }

    /** The travelling bookseller sells the day's skill books from the stock, each once for its price; none while books are off. */
    static void theBooksellerSellsTheDaysSkillBooks(GameTestHelper helper) {
        var level = helper.getLevel();
        var seller = helper.spawn(EntityType.ARMOR_STAND, 1, 2, 1);
        var stall = new Stall(seller, BookStall.WARES);
        long day = level.getGameTime() / 24_000L;
        var books = stall.offersOn(day).stream().filter(offer -> offer.getResult().is(SkillBookItem.get())).toList();
        helper.assertTrue(books.size() >= 2 && books.size() <= 4, "the bookseller has the stock's two to four books: " + books.size());
        for (var offer : books) {
            var book = Readings.book(offer.getResult()).orElseThrow();
            helper.assertTrue(offer.getBaseCostA().is(Items.EMERALD) && offer.getBaseCostA().getCount() == Math.clamp(book.price(), 1, 64),
                    "each book costs its own price in emeralds: " + book.id() + " " + offer.getBaseCostA());
            helper.assertTrue(offer.getMaxUses() == 1, "and is sold once");
        }
        helper.assertTrue(new Stall(seller, BookStall.WARES).offersOn(day).stream().map(offer -> Readings.book(offer.getResult()).map(Book::id))
                        .toList().equals(books.stream().map(offer -> Readings.book(offer.getResult()).map(Book::id)).toList()),
                "the same day, the same books for everyone");
        var before = Readings.enabledBy(on -> false);
        try {
            helper.assertTrue(new Stall(seller, BookStall.WARES).offersOn(day + 1).stream().noneMatch(offer -> offer.getResult().is(SkillBookItem.get())),
                    "books switched off: the bookseller sells none");
        } finally {
            Readings.enabledBy(before);
        }
        seller.discard();
        helper.succeed();
    }
}
