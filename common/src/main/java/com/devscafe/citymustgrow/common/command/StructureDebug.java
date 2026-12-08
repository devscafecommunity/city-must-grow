package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.app.VillageDesigns;
import com.devscafe.citymustgrow.core.structure.Brief;
import com.devscafe.citymustgrow.core.structure.HouseGenerator;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Storage;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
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
 * <li>{@code house [seed] [width depth] [floors beds] [palette]}: the nearest village builds a
 * generated house as it builds any other (it pays for it, a builder raises it, its repairs know
 * it), with beds of its colour;
 * <li>{@code place [seed] [width depth] [floors beds] [palette]}: a generated house raised at once
 * beside whoever asks, for nothing and for no village, to look at what a seed gives.
 * </ul>
 *
 * Without a palette ({@code oak}, {@code spruce_stone}, {@code sandstone_brick}...) the house is in
 * the one the nearest village builds in ({@link VillageDesigns#palette}).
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

    /** What was asked for: 0 for a size the seed picks, no palette for the nearest village's. */
    private record Asked(long seed, int width, int depth, int floors, int beds, Optional<String> palette) {
    }

    @FunctionalInterface
    private interface Action {
        int run(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Asked asked);
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command(Supplier<Optional<ServerRuntime>> runtime) {
        var debug = new StructureDebug(runtime);
        return literal("structure")
                .then(debug.sized(literal("house"), StructureDebug::build))
                .then(debug.sized(literal("place"), StructureDebug::place));
    }

    /** {@code name}, {@code name <seed>}, {@code name <seed> <width> <depth>}, then {@code <floors> <beds>}, then {@code <palette>}. */
    private LiteralArgumentBuilder<CommandSourceStack> sized(LiteralArgumentBuilder<CommandSourceStack> name, Action action) {
        var size = IntegerArgumentType.integer(HouseGenerator.MIN_SIZE, HouseGenerator.MAX_SIZE);
        return name
                .executes(ctx -> run(ctx, action, new Asked(ctx.getSource().getLevel().getGameTime(), 0, 0, 1, 1, Optional.empty())))
                .then(argument("seed", LongArgumentType.longArg())
                        .executes(ctx -> run(ctx, action, new Asked(LongArgumentType.getLong(ctx, "seed"), 0, 0, 1, 1,
                                Optional.empty())))
                        .then(argument("width", size).then(argument("depth", size)
                                .executes(ctx -> run(ctx, action, asked(ctx, 1, 1, Optional.empty())))
                                .then(argument("floors", IntegerArgumentType.integer(1, HouseGenerator.MAX_FLOORS))
                                        .then(argument("beds", IntegerArgumentType.integer(1, HouseGenerator.MAX_BEDS))
                                                .executes(ctx -> run(ctx, action, asked(ctx,
                                                        IntegerArgumentType.getInteger(ctx, "floors"),
                                                        IntegerArgumentType.getInteger(ctx, "beds"), Optional.empty())))
                                                .then(argument("palette", StringArgumentType.word())
                                                        .executes(ctx -> run(ctx, action, asked(ctx,
                                                                IntegerArgumentType.getInteger(ctx, "floors"),
                                                                IntegerArgumentType.getInteger(ctx, "beds"),
                                                                Optional.of(StringArgumentType.getString(ctx, "palette")))))))))));
    }

    private static Asked asked(CommandContext<CommandSourceStack> context, int floors, int beds, Optional<String> palette) {
        return new Asked(LongArgumentType.getLong(context, "seed"), IntegerArgumentType.getInteger(context, "width"),
                IntegerArgumentType.getInteger(context, "depth"), floors, beds, palette);
    }

    private int run(CommandContext<CommandSourceStack> context, Action action, Asked asked) {
        if (asked.palette().isPresent() && Palettes.find(asked.palette().get()).isEmpty()) {
            return fail(context, "no palette " + asked.palette().get() + " (a wood or sandstone, then _stone or _brick)");
        }
        return runtime.get()
                .flatMap(server -> server.dimension(context.getSource().getLevel().dimension()))
                .map(dimension -> action.run(context, dimension, asked))
                .orElseGet(() -> fail(context, "no City Must Grow data for this dimension"));
    }

    private static int build(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Asked asked) {
        long seed = asked.seed();
        var nearest = dimension.nearestVillage(BlockPos.containing(context.getSource().getPosition()), NEAREST_VILLAGE_RANGE);
        if (nearest.isEmpty()) {
            return fail(context, "no village within " + NEAREST_VILLAGE_RANGE + " blocks");
        }
        var village = nearest.get();
        long start = System.nanoTime();
        var recipe = design(asked, asked.palette().orElseGet(() -> VillageDesigns.palette(village)), Storage.BASE / 2);
        if (recipe.isEmpty()) {
            return fail(context, "no sound house for seed " + seed);
        }
        // Dressed as the village dresses what it builds: its landscape's style, its colour.
        var blueprint = dimension.dressed(recipe.get().id(), village);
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

    private static int place(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Asked asked) {
        long seed = asked.seed();
        var here = BlockPos.containing(context.getSource().getPosition());
        var palette = asked.palette().orElseGet(() -> dimension.nearestVillage(here, NEAREST_VILLAGE_RANGE)
                .map(VillageDesigns::palette).orElse(Palettes.DEFAULT));
        long start = System.nanoTime();
        var recipe = design(asked, palette, Long.MAX_VALUE);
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

    /** A house of the size asked for, or of a size the seed picks, taking no more than {@code bound} of any one material. */
    private static Optional<StructureRecipe> design(Asked asked, String palette, long bound) {
        boolean sized = asked.width() > 0;
        return Structures.design(new Brief(HouseGenerator.TYPE, asked.floors(), asked.beds(),
                sized ? asked.width() : HouseGenerator.MIN_SIZE, sized ? asked.width() : COSY,
                sized ? asked.depth() : HouseGenerator.MIN_SIZE, sized ? asked.depth() : COSY, palette, bound, asked.seed()));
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
