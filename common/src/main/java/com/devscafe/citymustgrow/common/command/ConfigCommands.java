package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.config.ConfigFile;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.mojang.brigadier.CommandDispatcher;
import java.util.ArrayList;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;

/**
 * {@code /citymustgrow config reload} (re-reads the server config file) and
 * {@code /citymustgrow debug why-not-village <pos>} (why a bell near a position is not a village).
 */
public final class ConfigCommands {

    private static final String PREFIX = "[City Must Grow] ";

    private ConfigCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, ConfigFile config,
                                Supplier<Optional<ServerRuntime>> runtime) {
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("config").then(literal("reload").executes(context -> {
                    var problems = new ArrayList<String>();
                    boolean read = config.reload(context.getSource().getServer().getWorldPath(LevelResource.ROOT),
                            problems::add);
                    problems.forEach(problem -> context.getSource().sendFailure(Component.literal(PREFIX + problem)));
                    if (read) {
                        context.getSource().sendSuccess(() -> Component.literal(PREFIX + "config reloaded from "
                                + ConfigFile.PATH), false);
                    }
                    return read ? 1 : 0;
                })))
                .then(literal("debug").then(literal("why-not-village")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(context -> {
                            var pos = BlockPosArgument.getBlockPos(context, "pos");
                            var lines = runtime.get()
                                    .flatMap(server -> server.dimension(context.getSource().getLevel().dimension()))
                                    .map(dimension -> dimension.explainSettlements(pos))
                                    .orElse(java.util.List.of("City Must Grow is not running in this dimension"));
                            lines.forEach(line -> context.getSource().sendSuccess(() -> Component.literal(PREFIX + line), false));
                            return lines.size();
                        })))));
    }
}
