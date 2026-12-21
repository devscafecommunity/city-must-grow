package com.devscafe.citymustgrow.common.reading;

import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.reading.Book;
import com.devscafe.citymustgrow.core.reading.Bookmark;
import com.devscafe.citymustgrow.core.reading.ReadingLog;
import com.devscafe.citymustgrow.protocol.BookQuote;
import com.devscafe.citymustgrow.protocol.ReadingView;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * What the rest of the mod asks of skill books (decision livros): a book used, a book carried for a
 * while, a book closed, a player's reading as the sheet shows it, and the perks books unlocked. The
 * rules are the core's ({@link ReadingLog}); the logs are kept with the overworld, the bookmarks in
 * the books. With the {@code reading} system (or {@code progression}) off, no book is read.
 */
public final class Readings {

    /** How often (ticks) a carried book is read: once a second. */
    public static final int STEP = 20;

    /** Books weighed for whoever steals (the bandits): their price, half again to their reader in the middle of them. */
    public static final ValuableItems VALUABLES = new ValuableItems() {
        @Override
        public int worth(ItemStack stack) {
            return book(stack).map(Book::price).orElse(0);
        }

        @Override
        public boolean inProgress(ServerPlayer owner, ItemStack stack) {
            return mark(stack).filter(found -> found.of(owner.getUUID())).isPresent();
        }
    };

    /** A book stolen with its reader's bookmark in it: the reader is told; the bookmark stays in the book. */
    public static final TheftHook THEFT = (victim, taken) -> {
        if (VALUABLES.inProgress(victim, taken)) {
            book(taken).ifPresent(found -> victim.sendSystemMessage(Component.translatable("citymustgrow.reading.stolen",
                    Component.translatable(found.title())).withStyle(ChatFormatting.RED)));
        }
    };

    private static volatile Predicate<ServerLevel> enabled = level -> true;

    private Readings() {
    }

    /** Set once by the composition root: whether books are read in a level (the {@code reading} switch); the switch it replaced. */
    public static Predicate<ServerLevel> enabledBy(Predicate<ServerLevel> switchedOn) {
        var before = enabled;
        enabled = switchedOn;
        return before;
    }

    /** Whether books teach in {@code level}: the reading system and the sheet both on. */
    public static boolean on(ServerLevel level) {
        return enabled.test(level) && Sheets.on(level);
    }

    /** The world's reading logs. */
    public static ReadingSavedData data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(ReadingSavedData.TYPE);
    }

    public static ReadingLog of(ServerLevel level, UUID player) {
        return data(level).log(player);
    }

    /** The perks books unlocked for {@code player} (the sheet counts them beside its own). */
    public static List<String> perks(ServerLevel level, UUID player) {
        return of(level, player).perks();
    }

    /** The book in force a stack is, if any. */
    public static Optional<Book> book(ItemStack stack) {
        return Optional.ofNullable(stack.get(BookComponents.book())).flatMap(Books::get);
    }

    public static Optional<Bookmark> mark(ItemStack stack) {
        return Optional.ofNullable(stack.get(BookComponents.bookmark()));
    }

    /** A new copy of {@code book}, dressed. */
    public static ItemStack stack(Book book) {
        var stack = new ItemStack(SkillBookItem.get());
        stack.set(BookComponents.book(), book.id());
        BookLooks.dress(stack, book);
        return stack;
    }

    /** {@code player} used {@code stack}: begun, taken up, told how far, or closed (decision livros §3). */
    public static void use(ServerPlayer player, ItemStack stack) {
        var level = player.level();
        var data = data(level);
        var log = data.log(player.getUUID());
        var book = book(stack);
        var mark = mark(stack);
        switch (log.decide(book, player.getUUID(), mark, on(level))) {
            case BLANK -> say(player, Component.translatable("citymustgrow.reading.blank"));
            case OFF -> say(player, Component.translatable("citymustgrow.reading.off"));
            case KNOWN -> ClientPayloads.send(player, quote(book.orElseThrow(), 0, "", true));
            case FINISH -> finish(player, stack, book.orElseThrow());
            case PROGRESS -> say(player, progress(book.orElseThrow(), mark.orElseThrow()));
            case RESUME, START -> open(player, stack, book.orElseThrow(), mark);
        }
        ClientPayloads.send(player, view(player));
    }

    private static void open(ServerPlayer player, ItemStack stack, Book book, Optional<Bookmark> mark) {
        var data = data(player.level());
        var opened = data.log(player.getUUID()).open(book, player.getUUID(), mark);
        stack.set(BookComponents.bookmark(), opened.mark());
        data.put(player.getUUID(), opened.log());
        var key = opened.mark().read() > 0 ? "citymustgrow.reading.resumed" : "citymustgrow.reading.started";
        say(player, Component.translatable(key, Component.translatable(book.title()), days(book.readingTicks() - opened.mark().read())));
    }

    /**
     * {@code stack}, carried by {@code player}, was carried {@code ticks} more: dressed if it was not,
     * and read on if it is the book under way with their bookmark in it. The last page tells them to close it.
     */
    public static void tick(ServerPlayer player, ItemStack stack, int ticks) {
        var book = book(stack);
        book.ifPresent(found -> BookLooks.dress(stack, found));
        var level = player.level();
        var mark = mark(stack);
        if (book.isEmpty() || mark.isEmpty() || !on(level) || !underWay(data(level).log(player.getUUID()), player.getUUID(), mark.get())) {
            return;
        }
        var next = mark.get().advance(ticks);
        stack.set(BookComponents.bookmark(), next);
        var data = data(level);
        data.put(player.getUUID(), data.log(player.getUUID()).seen(next));
        if (next.ready()) {
            player.sendSystemMessage(Component.translatable("citymustgrow.reading.ready", Component.translatable(book.get().title()))
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    /** Whether {@code mark} is the reader's book under way, not read to the end yet. */
    private static boolean underWay(ReadingLog log, UUID reader, Bookmark mark) {
        return mark.of(reader) && !mark.ready() && log.current().filter(current -> current.copy() == mark.copy()).isPresent();
    }

    /** The book under way on {@code player}, if they carry it. */
    public static Optional<ItemStack> carried(ServerPlayer player) {
        var log = of(player.level(), player.getUUID());
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            var mark = mark(stack);
            if (mark.isPresent() && mark.get().of(player.getUUID())
                    && log.current().filter(current -> current.copy() == mark.get().copy()).isPresent()) {
                return Optional.of(stack);
            }
        }
        return Optional.empty();
    }

    /** {@code ticks} of reading at once, on the book under way the player carries (debug, tests); whether there was one. */
    public static boolean advance(ServerPlayer player, int ticks) {
        var carried = carried(player);
        carried.ifPresent(stack -> tick(player, stack, ticks));
        return carried.isPresent();
    }

    private static void finish(ServerPlayer player, ItemStack stack, Book book) {
        var level = player.level();
        var data = data(level);
        var log = data.log(player.getUUID());
        var sheets = Sheets.data(level);
        var roll = ReadingLog.roll(level.getSeed(), player.getUUID(), book.id(), log.finished().size());
        var study = log.finish(book, sheets.sheet(player.getUUID()), PerkTree.DEFAULT, roll);
        sheets.put(player.getUUID(), study.sheet());
        data.put(player.getUUID(), study.log());
        stack.remove(BookComponents.bookmark());
        study.raised().forEach(skill -> say(player, Component.translatable("citymustgrow.sheet.raised", BookLooks.skill(skill),
                study.sheet().level(skill))));
        // In the chat too: the chronicle of the player's days keeps what they read.
        player.sendSystemMessage(Component.translatable("citymustgrow.reading.closed", Component.translatable(book.title()),
                Component.translatable(book.quote()), Component.translatable(book.author())).withStyle(ChatFormatting.ITALIC));
        study.perk().ifPresent(perk -> player.sendSystemMessage(Component.translatable("citymustgrow.reading.unlocked",
                Component.translatable("citymustgrow.sheet.perk." + perk)).withStyle(ChatFormatting.GREEN)));
        ClientPayloads.send(player, quote(book, book.xp(), study.perk().orElse(""), false));
    }

    private static BookQuote quote(Book book, int xp, String perk, boolean again) {
        return new BookQuote(book.title(), book.author(), book.quote(), book.skill().key(), xp, perk, again);
    }

    private static Component progress(Book book, Bookmark mark) {
        return Component.translatable("citymustgrow.reading.progress", Component.translatable(book.title()),
                Math.round(mark.fraction() * 100), days(mark.total() - mark.read()));
    }

    /** {@code ticks} as days of the game, to a tenth. */
    static String days(int ticks) {
        return String.format(Locale.ROOT, "%.1f", Math.max(0, ticks) / (double) Book.TICKS_PER_DAY);
    }

    private static void say(ServerPlayer player, Component words) {
        player.displayClientMessage(words, true);
    }

    /** {@code player}'s reading as the sheet's reading tab shows it. */
    public static ReadingView view(ServerPlayer player) {
        var level = player.level();
        return ReadingViews.of(on(level), of(level, player.getUUID()), Books.all(), carried(player));
    }
}
