package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.defense.CivilianOrder;
import com.devscafe.citymustgrow.core.defense.GuardOrder;
import com.devscafe.citymustgrow.core.defense.Threat;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.ToIntBiFunction;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug threats}, {@code debug alarm} and {@code debug ai why <guard>}: what the nearest village's defense
 * knows and decided, and a way to sound its alarm as the bell would. Registered next to
 * {@link DebugCommand} (Brigadier merges the {@code debug} node), so the defense keeps its commands
 * to itself.
 */
public final class DefenseDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final int NEAREST_VILLAGE_RANGE = 128;

    private final Supplier<Optional<ServerRuntime>> runtime;

    private DefenseDebug(Supplier<Optional<ServerRuntime>> runtime) {
        this.runtime = runtime;
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Supplier<Optional<ServerRuntime>> runtime) {
        var command = new DefenseDebug(runtime);
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug")
                        .then(literal("threats").executes(ctx -> command.withNearestVillage(ctx, DefenseDebug::threats)))
                        .then(literal("care").executes(ctx -> command.withNearestVillage(ctx, DefenseDebug::care)))
                        .then(literal("alarm").executes(ctx -> command.withNearestVillage(ctx, DefenseDebug::alarm)))
                        .then(literal("ai").then(literal("why").then(Commands.argument("guard", StringArgumentType.word())
                                .executes(ctx -> command.withNearestVillage(ctx, DefenseDebug::why)))))));
    }

    /** Lists the village's known threats and last orders; the result is the number of known threats. */
    private static int threats(CommandContext<CommandSourceStack> context, VillageDefenseView view) {
        var defense = view.dimension().defense();
        return defense.report(view.village().id())
                .map(report -> {
                    reply(context, ("%s: alarm=%s squad=%s hired=%d borrowed=%d shelters=%d indoors=%d"
                            + "\nno way to: %s round points, %d threats\nthreats: %s\nguards: %s"
                            + "\nvillagers: %s").formatted(
                            view.village().name(), report.alarm() ? "on" : "off",
                            report.squad().name().toLowerCase(Locale.ROOT),
                            defense.hiredGuards(view.village().id()).size(), report.borrowed().size(), report.shelters(),
                            report.indoors(),
                            report.noWay().stream().map(DefenseDebug::describe).collect(Collectors.joining(", ", "[", "]")),
                            report.outOfReach().size(),
                            report.threats().stream().map(DefenseDebug::describe).collect(Collectors.joining(", ", "[", "]")),
                            report.guards().stream().map(DefenseDebug::describe).collect(Collectors.joining(", ", "[", "]")),
                            report.civilians().stream().map(DefenseDebug::describe).collect(Collectors.joining(", ", "[", "]"))));
                    return report.threats().size();
                })
                .orElseGet(() -> fail(context, view.village().name() + " is not being defended (no player near)"));
    }

    /** Why a guard (an id or the first characters of one) does what it does: its order and what held it. */
    private static int why(CommandContext<CommandSourceStack> context, VillageDefenseView view) {
        var wanted = StringArgumentType.getString(context, "guard").toLowerCase(Locale.ROOT);
        var defense = view.dimension().defense();
        var guards = defense.hiredGuards(view.village().id()).stream()
                .filter(id -> id.toString().startsWith(wanted)).toList();
        if (guards.size() != 1) {
            return fail(context, guards.isEmpty() ? "no guard of " + view.village().name() + " starts with " + wanted
                    : guards.size() + " guards start with " + wanted + ", be more specific");
        }
        return defense.why(view.village().id(), guards.getFirst())
                .map(text -> reply(context, short8(guards.getFirst()) + " " + text))
                .orElseGet(() -> fail(context, short8(guards.getFirst()) + " has not been given an order yet"));
    }

    /** The cleric's coverage and what it did last (R3.21). */
    private static int care(CommandContext<CommandSourceStack> context, VillageDefenseView view) {
        return view.dimension().defense().care(view.village().id())
                .map(text -> reply(context, view.village().name() + ": " + text))
                .orElseGet(() -> reply(context, view.village().name() + ": no care report yet"));
    }

    private static int alarm(CommandContext<CommandSourceStack> context, VillageDefenseView view) {
        view.dimension().defense().soundAlarm(view.village());
        return reply(context, view.village().name() + " sounds the alarm: villagers take refuge, guards hold");
    }

    private record VillageDefenseView(DimensionRuntime dimension, Village village) {
    }

    private int withNearestVillage(CommandContext<CommandSourceStack> context,
                                   ToIntBiFunction<CommandContext<CommandSourceStack>, VillageDefenseView> action) {
        var source = context.getSource();
        return runtime.get()
                .flatMap(server -> server.dimension(source.getLevel().dimension()))
                .map(dimension -> dimension.nearestVillage(BlockPos.containing(source.getPosition()), NEAREST_VILLAGE_RANGE)
                        .map(village -> action.applyAsInt(context, new VillageDefenseView(dimension, village)))
                        .orElseGet(() -> fail(context, "no village within " + NEAREST_VILLAGE_RANGE + " blocks")))
                .orElseGet(() -> fail(context, "City Must Grow is not running in this dimension"));
    }

    private static String describe(Threat threat) {
        return short8(threat.id()) + " @ " + describe(threat.position());
    }

    private static String describe(GuardOrder order) {
        var guard = short8(order.guard()) + " ";
        return guard + switch (order) {
            case GuardOrder.Intercept intercept -> "intercepts " + short8(intercept.threat()) + " @ " + describe(intercept.at());
            case GuardOrder.Muster muster -> "musters @ " + describe(muster.point());
            case GuardOrder.Escort escort -> "escorts " + short8(escort.civilian());
            case GuardOrder.HoldRally hold -> "holds " + describe(hold.rally());
            case GuardOrder.Round round -> "on night round to " + describe(round.waypoint());
            case GuardOrder.Rest rest -> "rests @ " + describe(rest.at());
            case GuardOrder.Post post -> "posted @ " + describe(post.at());
            case GuardOrder.Patrol patrol -> "patrols";
        };
    }

    private static String describe(CivilianOrder order) {
        var villager = short8(order.civilian()) + " ";
        return villager + switch (order) {
            case CivilianOrder.Shelter shelter -> "shelters @ " + describe(shelter.rally());
            case CivilianOrder.FleeFrom flee -> "flees from " + describe(flee.danger());
        };
    }

    private static String describe(Position position) {
        return position.x() + " " + position.y() + " " + position.z();
    }

    private static String short8(UUID id) {
        return id.toString().substring(0, 8);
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
