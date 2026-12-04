package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * {@code /citymustgrow debug actor <persona> [count]}: spawns actors of a persona at the source, to
 * look at them or measure them ({@code debug actor citymustgrow:guard 100} for the tick-cost spike).
 */
public final class ActorDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final int MAX_COUNT = 200;
    /** Spawned actors are spread over a square this many blocks wide, so they do not stack. */
    private static final int SPREAD = 16;

    private ActorDebug() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Personas personas) {
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug")
                        .then(literal("actor")
                                .then(argument("persona", IdentifierArgument.id())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                personas.ids().stream().map(ResourceId::toString), builder))
                                        .executes(ctx -> spawn(ctx, personas, 1))
                                        .then(argument("count", IntegerArgumentType.integer(1, MAX_COUNT))
                                                .executes(ctx -> spawn(ctx, personas,
                                                        IntegerArgumentType.getInteger(ctx, "count"))))))));
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx, Personas personas, int count) {
        var source = ctx.getSource();
        var id = IdentifierArgument.getId(ctx, "persona");
        var persona = personas.get(ResourceId.of(id.getNamespace(), id.getPath()));
        if (persona.isEmpty()) {
            source.sendFailure(Component.literal(PREFIX + "no persona " + id + "; known: " + personas.ids()));
            return 0;
        }
        var origin = BlockPos.containing(source.getPosition());
        int side = (int) Math.ceil(Math.sqrt(count));
        int step = Math.max(1, SPREAD / side);
        for (int i = 0; i < count; i++) {
            // One actor right where the source stands; a crowd on the ground around it.
            var pos = count == 1 ? origin : source.getLevel().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    origin.offset((i % side) * step - SPREAD / 2, 0, (i / side) * step - SPREAD / 2));
            Actor.spawn(source.getLevel(), persona.get(), pos);
        }
        source.sendSuccess(() -> Component.literal(PREFIX + "spawned " + count + " " + id), true);
        return count;
    }
}
