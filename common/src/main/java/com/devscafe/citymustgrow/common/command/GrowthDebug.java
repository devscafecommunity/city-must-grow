package com.devscafe.citymustgrow.common.command;

import com.devscafe.citymustgrow.common.building.LevelGrowth;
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
 * and, on demand, its decision right now (with how long the decision took, lot planning included);
 * {@code debug grow why} shows its reasoning (R2.12).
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
                    .map(type -> type.id().toString())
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

    /**
     * Every need as the nearest village ranks it: how hard it presses, its score, whether the
     * village is saving for one of its answers, each building of its ladder with why it is or is
     * not an answer now, and for the first answer its cost and whether the stock affords it; then
     * the village's level with what it lacks for the next, and its last decision. Returns the
     * number of needs it acts on.
     */
    static int why(CommandContext<CommandSourceStack> context, DimensionRuntime dimension) {
        return withNearestVillage(context, dimension, village -> {
            dimension.growth().countHomes(village);
            var reasons = dimension.growth().why(village);
            var lines = reasons.stream().map(reason -> describe(reason, dimension.growth())).collect(Collectors.joining("\n"));
            reply(context, "%s pop=%d homes=%d building=%s\n%s\n%s\nlast decision: %s\norders: %s".formatted(village.name(),
                    village.population(), village.homes(), village.construction()
                            .map(work -> work.replaces().map(old -> (work.absorbs().isEmpty() ? "improving " : "joining a neighbour to ")
                                    + old.lot().building().path() + " into " + work.lot().building().path())
                                    .orElse(work.demolition() ? "taking down " + work.lot().building().path()
                                            : work.repair() ? "repairing" : "yes"))
                            .orElse("no"),
                    describe(dimension.growth().progress(village)), lines,
                    describe(dimension.growth().lastDecision(village.id())), orders(dimension, village)));
            return (int) reasons.stream().filter(reason -> reason.ranked().wanted()).count();
        });
    }

    /** What the village ordered from merchants and when it arrives (decision village-progression §15). */
    private static String orders(DimensionRuntime dimension, Village village) {
        var open = dimension.orders().open(village.id());
        return open.isEmpty() ? "none on the road" : open.stream()
                .map(order -> "ordered " + com.devscafe.citymustgrow.common.order.LevelOrders.describe(order))
                .collect(Collectors.joining("; "));
    }

    private static String describe(LevelGrowth.Reason reason, LevelGrowth growth) {
        var ranked = reason.ranked();
        String state = ranked.wanted() ? "wanted" : ranked.pressure() <= 0 ? "not pressing"
                : ranked.acts() ? "works only" : "no answer";
        var ladder = ranked.considered().stream()
                .map(considered -> "%s%s%s %s%s".formatted(considered.work() ? "work " : "", considered.id().path(),
                        considered.work() ? "" : growth.improvedFrom(considered.id()).stream().findFirst()
                                .map(from -> " (improves a " + from.path() + ")").orElse(""), switch (considered.standing()) {
                    case OPEN -> "open";
                    case NOT_NEEDED -> "not needed";
                    case LOCKED -> "locked by level";
                    case NEEDS_CARTOGRAPHER -> "needs a better cartographer";
                    case NO_TEMPLATE -> "has no template here";
                    case UNKNOWN -> "unknown";
                }, considered.forNextLevel() ? " (for the next level)" : ""))
                .collect(Collectors.joining(", ", "[", "]"));
        var first = ranked.answers().isEmpty() ? "" : "; %s costs %d, %s%s".formatted(ranked.answers().getFirst().id().path(),
                ranked.cost(), reason.affordable() ? "affordable" : "not affordable",
                reason.template().map(template -> " -> " + template).orElse(" -> no template"));
        return "%s %s: pressure %.1f, score %.1f%s %s%s".formatted(ranked.need().id().path(), state, ranked.pressure(),
                ranked.score(), ranked.committed() ? " (saving for it)" : "", ladder, first);
    }

    /** The village's level and, one per line, what it lacks for the next with what each metric reads now. */
    private static String describe(LevelGrowth.Progress progress) {
        return rising(progress) + holding(progress);
    }

    private static String rising(LevelGrowth.Progress progress) {
        var header = "level %d of %d".formatted(progress.level(), progress.top());
        if (progress.level() >= progress.top()) {
            return header + ": the highest there is";
        }
        if (progress.lacking().isEmpty()) {
            return header + ": has all it takes for level %d, rises at its next look".formatted(progress.level() + 1);
        }
        return header + "; for level %d:\n".formatted(progress.level() + 1) + lacks(progress.lacking());
    }

    /** What the village is short of for the level it has, and how near that brings it to falling; nothing if it holds it. */
    private static String holding(LevelGrowth.Progress progress) {
        var holding = progress.holding();
        return holding.shortOf().isEmpty() ? "" : "\nshort of its own level, judged so %d of the %d days in a row after which it falls to level %d:\n"
                .formatted(holding.shortDays(), holding.fallsAfter(), progress.level() - 1) + lacks(holding.shortOf());
    }

    private static String lacks(List<LevelGrowth.Lacking> lacking) {
        return lacking.stream()
                .map(lack -> "  lacks %s (now %s)".formatted(lack.requirement().text(), lack.readings().entrySet()
                        .stream().map(reading -> "%s = %s".formatted(reading.getKey(), number(reading.getValue())))
                        .collect(Collectors.joining(", "))))
                .collect(Collectors.joining("\n"));
    }

    private static String number(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : "%.1f".formatted(value);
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
