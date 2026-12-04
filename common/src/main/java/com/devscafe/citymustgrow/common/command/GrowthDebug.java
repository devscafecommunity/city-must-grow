package com.devscafe.citymustgrow.common.command;

import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.VillageGrowth;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.brigadier.context.CommandContext;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug needs} and {@code debug grow}: what the nearest village wants to build
 * and, on demand, its decision right now (with how long the decision took, lot planning included).
 */
final class GrowthDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final int NEAREST_VILLAGE_RANGE = 128;

    private GrowthDebug() {
    }

    /** Lists the nearest village's needs, most urgent first, and its last decision; returns the needs count. */
    static int needs(CommandContext<CommandSourceStack> context, DimensionRuntime dimension) {
        return withNearestVillage(context, dimension, village -> {
            dimension.growth().countHomes(village);
            var needs = dimension.growth().needs(village);
            var listed = needs.stream()
                    .map(type -> type.id() + " p=" + type.priority())
                    .collect(Collectors.joining(", ", "[", "]"));
            reply(context, "%s pop=%d homes=%d needs %s; last decision: %s".formatted(village.name(), village.population(),
                    village.homes(), listed, describe(dimension.growth().lastDecision(village.id()))));
            return needs.size();
        });
    }

    /** Makes the nearest village decide now; succeeds if a building started. */
    static int grow(CommandContext<CommandSourceStack> context, DimensionRuntime dimension) {
        return withNearestVillage(context, dimension, village -> {
            dimension.growth().countHomes(village);
            long start = System.nanoTime();
            var attempts = dimension.growth().decide(village);
            long micros = (System.nanoTime() - start) / 1_000;
            var message = "%s decided in %dus: %s".formatted(village.name(), micros, describe(attempts));
            boolean started = attempts.stream().anyMatch(attempt -> attempt.outcome() == Outcome.STARTED);
            return started ? reply(context, message) : fail(context, message);
        });
    }

    private static String describe(List<VillageGrowth.Attempt> attempts) {
        return attempts.isEmpty() ? "nothing tried" : attempts.stream()
                .map(attempt -> "%s %s -> %s".formatted(attempt.building(), attempt.template(),
                        attempt.outcome().name().toLowerCase(Locale.ROOT)))
                .collect(Collectors.joining(", "));
    }

    private static int withNearestVillage(CommandContext<CommandSourceStack> context, DimensionRuntime dimension,
                                          ToIntFunction<Village> action) {
        return dimension.nearestVillage(BlockPos.containing(context.getSource().getPosition()), NEAREST_VILLAGE_RANGE)
                .map(action::applyAsInt)
                .orElseGet(() -> fail(context, "no village within " + NEAREST_VILLAGE_RANGE + " blocks"));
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
