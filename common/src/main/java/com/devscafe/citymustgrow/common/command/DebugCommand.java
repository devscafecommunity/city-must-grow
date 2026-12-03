package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug ...}: operator tools to inspect the simulation.
 *
 * <p>Server-side only, so every message is a literal component (vanilla clients have no
 * translation keys for this mod).
 */
public final class DebugCommand {

    /** Debug-founded villages start with a couple of settlers so growth can be observed. */
    private static final int STARTING_POPULATION = 2;

    private final Supplier<Optional<ServerRuntime>> runtime;

    private DebugCommand(Supplier<Optional<ServerRuntime>> runtime) {
        this.runtime = runtime;
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                Supplier<Optional<ServerRuntime>> runtime) {
        var command = new DebugCommand(runtime);
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug")
                        .executes(ctx -> command.run(ctx, command::summary))
                        .then(literal("villages").executes(ctx -> command.run(ctx, command::villages)))
                        .then(literal("found")
                                .then(argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> command.run(ctx, command::found))))));
    }

    @FunctionalInterface
    private interface Action {
        int run(CommandContext<CommandSourceStack> context, ServerRuntime runtime);
    }

    private int run(CommandContext<CommandSourceStack> context, Action action) {
        return runtime.get()
                .map(server -> action.run(context, server))
                .orElseGet(() -> fail(context, "City Must Grow is not running on this server"));
    }

    private int summary(CommandContext<CommandSourceStack> context, ServerRuntime server) {
        var tick = server.lastTick();
        return reply(context, "[City Must Grow] villages=%d | last tick: jobs=%d pending=%d time=%dus".formatted(
                server.villages().all().size(), tick.jobsRun(), tick.jobsPending(), tick.elapsedNanos() / 1_000));
    }

    private int villages(CommandContext<CommandSourceStack> context, ServerRuntime server) {
        var lines = server.villages().all().stream().map(DebugCommand::describe).collect(Collectors.joining("\n"));
        return reply(context, lines.isEmpty() ? "[City Must Grow] no villages yet" : lines);
    }

    private int found(CommandContext<CommandSourceStack> context, ServerRuntime server) {
        var village = server.founder().found(new VillageId(UUID.randomUUID()),
                StringArgumentType.getString(context, "name"));
        village.growPopulation(STARTING_POPULATION);
        server.villages().save(village);
        return reply(context, "[City Must Grow] founded " + describe(village));
    }

    private static String describe(Village village) {
        return "%s (%s) pop=%d day=%d stock=%s".formatted(
                village.name(), village.id().toString().substring(0, 8), village.population(),
                village.simulatedUntil() / VillageSimulator.TICKS_PER_DAY, village.stockpile().snapshot());
    }

    private static int reply(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(Component.literal(message));
        return 0;
    }
}
