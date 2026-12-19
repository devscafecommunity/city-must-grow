package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.common.order.LevelOrders;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug orders [place|arrive]} (decision village-progression §15): the nearest
 * village's orders on the road and what it is watching; {@code place} makes it order now what its
 * next building lacks, without its days of patience; {@code arrive} brings its orders at once.
 */
public final class OrdersDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final int NEAREST_VILLAGE_RANGE = 128;

    @FunctionalInterface
    private interface VillageAction {
        int run(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village);
    }

    private final Supplier<Optional<ServerRuntime>> runtime;

    private OrdersDebug(Supplier<Optional<ServerRuntime>> runtime) {
        this.runtime = runtime;
    }

    /** The {@code orders} branch of {@code /citymustgrow debug}. */
    public static LiteralArgumentBuilder<CommandSourceStack> command(Supplier<Optional<ServerRuntime>> runtime) {
        var debug = new OrdersDebug(runtime);
        return literal("orders")
                .executes(ctx -> debug.withNearestVillage(ctx, OrdersDebug::show))
                .then(literal("place").executes(ctx -> debug.withNearestVillage(ctx, OrdersDebug::place)))
                .then(literal("arrive").executes(ctx -> debug.withNearestVillage(ctx, OrdersDebug::arrive)));
    }

    /** One line per order on the road, then what the village watches; the result is the number of orders. */
    private static int show(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var open = dimension.orders().open(village.id());
        var account = dimension.orders().book().account(village.id());
        var watching = account.watches().entrySet().stream()
                .map(watch -> "%s since day %d (%d lacking then)".formatted(watch.getKey(), watch.getValue().sinceDay() + 1,
                        watch.getValue().missingThen()))
                .collect(Collectors.joining(", "));
        reply(context, "%s: %s; watching %s; this week %d units for %d emeralds".formatted(village.name(),
                open.isEmpty() ? "no order on the road" : open.stream().map(order -> "ordered " + LevelOrders.describe(order))
                        .collect(Collectors.joining("; ")),
                watching.isEmpty() ? "nothing" : watching, account.weekUnits(), account.weekEmeralds()));
        return open.size();
    }

    /** The village orders now what its next building lacks (deciding first if it has not since the server started). */
    private static int place(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        if (dimension.growth().lastDecision(village.id()).isEmpty()) {
            dimension.growth().decide(village);
        }
        return dimension.orders().force(village)
                .map(order -> reply(context, "%s ordered %s".formatted(village.name(), LevelOrders.describe(order))))
                .orElseGet(() -> fail(context, "%s orders nothing: its next building lacks nothing it can buy, or it cannot pay"
                        .formatted(village.name())));
    }

    private static int arrive(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        int arrived = dimension.orders().arriveNow(village.id());
        return arrived > 0 ? reply(context, "%d orders reached %s".formatted(arrived, village.name()))
                : fail(context, "%s has no order on the road".formatted(village.name()));
    }

    private int withNearestVillage(CommandContext<CommandSourceStack> context, VillageAction action) {
        var pos = BlockPos.containing(context.getSource().getPosition());
        return runtime.get()
                .flatMap(server -> server.dimension(context.getSource().getLevel().dimension()))
                .map(dimension -> dimension.nearestVillage(pos, NEAREST_VILLAGE_RANGE)
                        .map(village -> action.run(context, dimension, village))
                        .orElseGet(() -> fail(context, "no village within " + NEAREST_VILLAGE_RANGE + " blocks")))
                .orElseGet(() -> fail(context, "City Must Grow is not running in this dimension"));
    }

    private static int reply(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendSuccess(() -> Component.literal(PREFIX + message), false);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(Component.literal(PREFIX + message));
        return 0;
    }
}
