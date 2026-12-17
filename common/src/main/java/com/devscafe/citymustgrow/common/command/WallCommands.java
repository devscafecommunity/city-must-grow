package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.WallExpansions;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;

/**
 * The player moves the nearest village's wall (RP.3): {@code /citymustgrow wall expand} marks
 * where they stand for the wall to take in ({@link WallExpansions}), {@code wall marks} lists and
 * shows the marks, {@code wall clear} takes them away. The cartographer redraws the wall round the
 * marks within a minute and the builder moves it, taking the old stretch down with its blocks back
 * to stock.
 */
public final class WallCommands {

    private static final String PREFIX = "[City Must Grow] ";
    /** The player must stand this near the village to mark its wall. */
    private static final int NEAREST_VILLAGE_RANGE = WallExpansions.MAX_REACH;

    private WallCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Supplier<Optional<ServerRuntime>> runtime) {
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("wall")
                        .then(literal("expand").executes(ctx -> withNearestVillage(ctx, runtime, WallCommands::expand)))
                        .then(literal("marks").executes(ctx -> withNearestVillage(ctx, runtime, WallCommands::marks)))
                        .then(literal("clear").executes(ctx -> withNearestVillage(ctx, runtime, WallCommands::clear)))
                        .then(literal("plan").executes(ctx -> withNearestVillage(ctx, runtime, WallCommands::plan)))));
    }

    /** What the wall is to be: its style, how much of the ring is walled, what is left open as water, its stairs. */
    private static int plan(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        return reply(context, village.name() + ": " + dimension.physicalWork().wallReport(village));
    }

    private interface VillageAction {
        int run(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village);
    }

    private static int expand(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var spot = SettlementScanner.position(sourcePos(context));
        var outcome = WallExpansions.mark(village, spot);
        if (outcome != WallExpansions.Outcome.MARKED) {
            return fail(context, "%s cannot take %d %d %d in: %s".formatted(village.name(), spot.x(), spot.y(), spot.z(),
                    outcome.name().toLowerCase(Locale.ROOT).replace('_', ' ')));
        }
        dimension.villages().save(village);
        show(context, spot.x(), spot.y(), spot.z());
        return reply(context, "%s will move its wall out to take %d %d %d in (%d/%d marks)".formatted(village.name(),
                spot.x(), spot.y(), spot.z(), WallExpansions.marks(village).size(), WallExpansions.MAX_MARKS));
    }

    private static int marks(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var marks = WallExpansions.marks(village);
        marks.forEach(mark -> show(context, mark.origin().x(), mark.origin().y(), mark.origin().z()));
        reply(context, village.name() + ": " + (marks.isEmpty() ? "no wall marks" : marks.stream()
                .map(mark -> "%d %d %d".formatted(mark.origin().x(), mark.origin().y(), mark.origin().z()))
                .collect(Collectors.joining(", "))));
        return marks.size();
    }

    private static int clear(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        int cleared = WallExpansions.clear(village);
        dimension.villages().save(village);
        return reply(context, "%s took away %d wall marks: its wall draws back to the village".formatted(village.name(), cleared));
    }

    private static int withNearestVillage(CommandContext<CommandSourceStack> context, Supplier<Optional<ServerRuntime>> runtime,
                                          VillageAction action) {
        var dimension = runtime.get().flatMap(server -> server.dimension(context.getSource().getLevel().dimension()));
        if (dimension.isEmpty()) {
            return fail(context, "City Must Grow is not running in this dimension");
        }
        return dimension.get().nearestVillage(sourcePos(context), NEAREST_VILLAGE_RANGE)
                .map(village -> action.run(context, dimension.get(), village))
                .orElseGet(() -> fail(context, "no village within " + NEAREST_VILLAGE_RANGE + " blocks"));
    }

    private static void show(CommandContext<CommandSourceStack> context, int x, int y, int z) {
        context.getSource().getLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, x + 0.5, y + 1.2, z + 0.5, 12,
                0.3, 0.6, 0.3, 0.0);
    }

    private static BlockPos sourcePos(CommandContext<CommandSourceStack> context) {
        return BlockPos.containing(context.getSource().getPosition());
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
