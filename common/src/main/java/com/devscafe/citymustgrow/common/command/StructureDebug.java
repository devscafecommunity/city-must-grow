package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.structure.Brief;
import com.devscafe.citymustgrow.core.structure.HouseGenerator;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug structure ...}: the structure generator, while it is not yet what
 * villages build by themselves.
 *
 * <ul>
 * <li>{@code house [seed] [width depth]}: the nearest village builds a generated house as it builds
 * any other (it pays for it, a builder raises it, its repairs know it), in the wood it holds most
 * of and with beds of its colour;
 * <li>{@code place [seed] [width depth]}: a generated house raised at once beside whoever asks, for
 * nothing and for no village, to look at what a seed gives.
 * </ul>
 *
 * Without a seed the game's time is one; the reply names the blueprint, whose id is its recipe:
 * {@code debug build <id>} builds the very same house again.
 */
public final class StructureDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final int NEAREST_VILLAGE_RANGE = 128;
    private static final ResourceId HOUSE = ResourceId.of("citymustgrow", "house");
    /** A house for one is at most this wide unless a size is asked for. */
    private static final int COSY = 9;
    /** A placed house stands this far from whoever asked, so they are not walled in. */
    private static final int ASIDE = 2;

    private final Supplier<Optional<ServerRuntime>> runtime;

    private StructureDebug(Supplier<Optional<ServerRuntime>> runtime) {
        this.runtime = runtime;
    }

    @FunctionalInterface
    private interface Action {
        int run(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, long seed, int width, int depth);
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command(Supplier<Optional<ServerRuntime>> runtime) {
        var debug = new StructureDebug(runtime);
        return literal("structure")
                .then(debug.sized(literal("house"), StructureDebug::build))
                .then(debug.sized(literal("place"), StructureDebug::place));
    }

    /** {@code name}, {@code name <seed>} and {@code name <seed> <width> <depth>}. */
    private LiteralArgumentBuilder<CommandSourceStack> sized(LiteralArgumentBuilder<CommandSourceStack> name, Action action) {
        var size = IntegerArgumentType.integer(HouseGenerator.MIN_SIZE, HouseGenerator.MAX_SIZE);
        return name
                .executes(ctx -> run(ctx, action, ctx.getSource().getLevel().getGameTime(), 0, 0))
                .then(argument("seed", LongArgumentType.longArg())
                        .executes(ctx -> run(ctx, action, LongArgumentType.getLong(ctx, "seed"), 0, 0))
                        .then(argument("width", size).then(argument("depth", size)
                                .executes(ctx -> run(ctx, action, LongArgumentType.getLong(ctx, "seed"),
                                        IntegerArgumentType.getInteger(ctx, "width"),
                                        IntegerArgumentType.getInteger(ctx, "depth"))))));
    }

    private int run(CommandContext<CommandSourceStack> context, Action action, long seed, int width, int depth) {
        return runtime.get()
                .flatMap(server -> server.dimension(context.getSource().getLevel().dimension()))
                .map(dimension -> action.run(context, dimension, seed, width, depth))
                .orElseGet(() -> fail(context, "no City Must Grow data for this dimension"));
    }

    private static int build(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, long seed, int width,
                             int depth) {
        var nearest = dimension.nearestVillage(BlockPos.containing(context.getSource().getPosition()), NEAREST_VILLAGE_RANGE);
        if (nearest.isEmpty()) {
            return fail(context, "no village within " + NEAREST_VILLAGE_RANGE + " blocks");
        }
        var village = nearest.get();
        long start = System.nanoTime();
        var recipe = design(seed, width, depth, Palettes.forStock(village.stockpile()::amount));
        if (recipe.isEmpty()) {
            return fail(context, "no sound house for seed " + seed);
        }
        // The village's colour, and no style: the palette already follows its stock.
        var blueprint = new Look(Look.NO_STYLE, Look.colourOf(village)).on(recipe.get().id());
        var outcome = dimension.startConstruction(village, HOUSE, blueprint);
        long micros = (System.nanoTime() - start) / 1_000;
        if (outcome.isEmpty()) {
            return fail(context, "the game cannot read " + blueprint);
        }
        var cost = dimension.costOf(blueprint).orElseThrow();
        return outcome.get() == ConstructionService.Outcome.STARTED
                ? reply(context, "%s starts a generated house %s (seed %d, cost %s, designed in %dus)".formatted(
                        village.name(), blueprint, seed, cost, micros))
                : fail(context, "%s cannot build %s: %s (seed %d, cost %s, stock %s)".formatted(village.name(), blueprint,
                        outcome.get().name().toLowerCase(Locale.ROOT), seed, cost, village.stockpile().snapshot()));
    }

    private static int place(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, long seed, int width,
                             int depth) {
        var here = BlockPos.containing(context.getSource().getPosition());
        var palette = dimension.nearestVillage(here, NEAREST_VILLAGE_RANGE)
                .map(Village::stockpile).map(stock -> Palettes.forStock(stock::amount)).orElse(Palettes.DEFAULT);
        long start = System.nanoTime();
        var recipe = design(seed, width, depth, palette);
        if (recipe.isEmpty()) {
            return fail(context, "no sound house for seed " + seed);
        }
        var blueprint = recipe.get().id();
        // Its ground layer takes the place of the ground the source stands on.
        OptionalInt changed = dimension.raise(blueprint, here.offset(ASIDE, -1, ASIDE));
        long micros = (System.nanoTime() - start) / 1_000;
        return changed.isPresent()
                ? reply(context, "placed %s (seed %d): %d blocks changed, in %dus".formatted(blueprint, seed,
                        changed.getAsInt(), micros))
                : fail(context, "the game cannot read " + blueprint);
    }

    /** A house for one of the size asked for, or of a size the seed picks; within half the base storage. */
    private static Optional<StructureRecipe> design(long seed, int width, int depth, String palette) {
        long bound = Storage.BASE / 2;
        return Structures.design(width > 0
                ? Brief.sized(HouseGenerator.TYPE, 1, width, depth, palette, bound, seed)
                : new Brief(HouseGenerator.TYPE, 1, HouseGenerator.MIN_SIZE, COSY, HouseGenerator.MIN_SIZE, COSY, palette,
                        bound, seed));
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
