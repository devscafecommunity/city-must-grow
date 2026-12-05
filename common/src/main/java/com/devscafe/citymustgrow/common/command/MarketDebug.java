package com.devscafe.citymustgrow.common.command;

import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.trade.Markets;
import com.devscafe.citymustgrow.common.trade.TradeAuditLog;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Locale;
import java.util.UUID;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug prices|trades|market}: operator tools for the village markets.
 * Registered on its own; Brigadier merges it into the {@code /citymustgrow debug} tree.
 */
public final class MarketDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final int RANGE = 128;
    private static final int AUDIT_LINES = 20;
    /** Prices for the console, which has no reputation anywhere. */
    private static final TraderId NOBODY = new TraderId(new UUID(0, 0));

    private final Markets markets;

    private MarketDebug(Markets markets) {
        this.markets = markets;
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Markets markets) {
        var command = new MarketDebug(markets);
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug")
                        .then(literal("prices").executes(ctx -> command.withNearestVillage(ctx, village -> command.prices(ctx, village))))
                        .then(literal("trades").executes(ctx -> command.withNearestVillage(ctx, village -> command.trades(ctx, village))))
                        .then(literal("audit").executes(ctx -> command.audit(ctx, "*", "*"))
                                .then(argument("trader", word()).executes(ctx -> command.audit(ctx, getString(ctx, "trader"), "*"))
                                        .then(argument("item", word())
                                                .executes(ctx -> command.audit(ctx, getString(ctx, "trader"), getString(ctx, "item"))))))
                        .then(literal("market").executes(command::market))));
    }

    /** One line per good: stock, price now and what a stack fetches and costs; the result is the number of goods. */
    private int prices(CommandContext<CommandSourceStack> context, Village village) {
        var service = markets.service(context.getSource().getLevel());
        var trader = context.getSource().getPlayer() == null ? NOBODY : new TraderId(context.getSource().getPlayer().getUUID());
        var lines = service.market().prices().goods().stream()
                .flatMap(good -> service.quote(village, trader, good.item(), 64).stream())
                .map(quote -> "%s stock=%d price=%s sell%d=%d buy%d=%d".formatted(quote.item(), quote.stock(),
                        String.format(Locale.ROOT, "%.3f", quote.unitPrice()), quote.lot(), quote.sellValue(),
                        quote.buyLot(), quote.buyCost()))
                .toList();
        reply(context, "%s treasury=%d emeralds, %d goods:\n%s".formatted(village.name(),
                village.stockpile().amount(Market.CURRENCY), lines.size(), String.join("\n", lines)));
        return lines.size();
    }

    private int trades(CommandContext<CommandSourceStack> context, Village village) {
        var history = Markets.ledger(context.getSource().getLevel()).history(village.id());
        var lines = history.stream()
                .map(trade -> "t=%d %s %s %d %s for %d emeralds".formatted(trade.gameTime(),
                        trade.trader().value().toString().substring(0, 8), trade.side().name().toLowerCase(Locale.ROOT),
                        trade.quantity(), trade.item(), trade.emeralds()))
                .collect(Collectors.joining("\n"));
        reply(context, village.name() + ": " + (history.isEmpty() ? "no trades yet" : "\n" + lines));
        return history.size();
    }

    /** The latest trades of the whole world from the audit file, newest first; {@code *} matches anything. */
    private int audit(CommandContext<CommandSourceStack> context, String trader, String item) {
        var filter = new TradeAuditLog.Filter(any(trader), any(item), java.util.Optional.empty());
        var lines = Markets.auditLog(context.getSource().getLevel()).read(filter, AUDIT_LINES);
        reply(context, lines.isEmpty() ? "no trades in the audit file"
                : "time village trader side quantity item emeralds (newest first)\n" + String.join("\n", lines));
        return lines.size();
    }

    private static java.util.Optional<String> any(String value) {
        return "*".equals(value) ? java.util.Optional.empty() : java.util.Optional.of(value);
    }

    /** Opens the nearest village's market for the player running the command. */
    private int market(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        return markets.openNearest(player, RANGE) ? 1 : fail(context, "no village within " + RANGE + " blocks");
    }

    private int withNearestVillage(CommandContext<CommandSourceStack> context, ToIntFunction<Village> action) {
        var pos = BlockPos.containing(context.getSource().getPosition());
        return markets.nearestVillage(context.getSource().getLevel(), pos, RANGE)
                .map(action::applyAsInt)
                .orElseGet(() -> fail(context, "no village within " + RANGE + " blocks"));
    }

    private static void reply(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendSuccess(() -> Component.literal(PREFIX + message), false);
    }

    private static int fail(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(Component.literal(PREFIX + message));
        return 0;
    }
}
