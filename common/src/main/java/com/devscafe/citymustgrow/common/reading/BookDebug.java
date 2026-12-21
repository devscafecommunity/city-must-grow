package com.devscafe.citymustgrow.common.reading;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.core.reading.ReadingLog;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug book ...} (decision livros §8), for tests and for trying books before
 * the bookseller sells them: {@code list}, {@code give <id>}, {@code read <ticks>} (the book under
 * way, read faster than the game's days) and {@code forget} (the player's reading starts again).
 */
public final class BookDebug {

    private static final String PREFIX = "[City Must Grow] ";

    private BookDebug() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug").then(literal("book")
                        .then(literal("list").executes(BookDebug::list))
                        .then(literal("give").then(argument("book", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Books.all().keySet(), builder))
                                .executes(BookDebug::give)))
                        .then(literal("read").then(argument("ticks", IntegerArgumentType.integer(1)).executes(BookDebug::read)))
                        .then(literal("forget").executes(BookDebug::forget)))));
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + Books.all().size() + " books: " + Books.all().keySet()), false);
        return Books.all().size();
    }

    private static int give(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var id = StringArgumentType.getString(ctx, "book");
        var book = Books.get(id);
        if (book.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal(PREFIX + "no book " + id + "; known: " + Books.all().keySet()));
            return 0;
        }
        player.getInventory().add(Readings.stack(book.get()));
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + "gave " + id), false);
        return 1;
    }

    private static int read(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        int ticks = IntegerArgumentType.getInteger(ctx, "ticks");
        if (!Readings.advance(player, ticks)) {
            ctx.getSource().sendFailure(Component.literal(PREFIX + "no book under way on " + player.getName().getString()));
            return 0;
        }
        ClientPayloads.send(player, Readings.view(player));
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + "read " + ticks + " ticks"), false);
        return 1;
    }

    private static int forget(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        Readings.data(player.level()).put(player.getUUID(), ReadingLog.NEW);
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + "forgot " + player.getName().getString() + "'s reading"), false);
        return 1;
    }
}
