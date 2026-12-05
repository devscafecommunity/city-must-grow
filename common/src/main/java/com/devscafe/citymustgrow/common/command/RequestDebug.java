package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.request.Requests;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug requests}: opens the requests screen of the nearest villager that makes
 * things on request. Registered on its own; Brigadier merges it into the {@code /citymustgrow debug} tree.
 */
public final class RequestDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final double RANGE = Requests.REACH;

    private RequestDebug() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Requests requests) {
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug")
                        .then(literal("requests").executes(context -> open(context, requests)))));
    }

    private static int open(CommandContext<CommandSourceStack> context, Requests requests) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        if (requests.openNearest(player, RANGE)) {
            return 1;
        }
        context.getSource().sendFailure(Component.literal(PREFIX + "no villager that takes requests within " + (int) RANGE + " blocks"));
        return 0;
    }
}
