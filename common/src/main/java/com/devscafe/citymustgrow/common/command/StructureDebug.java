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
import com.devscafe.citymustgrow.core.structure.Refinements;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.structure.Survey;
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
 * beside whoever asks, for nothing and for no village, to look at what a seed gives;
 * <li>{@code gallery [count] [width depth] [floors beds] [palette]}: that many houses raised side
 * by side, one per seed (the seeds a survey draws), each with a sign saying which it is;
 * <li>{@code survey [seeds] [width depth] [floors beds] [palette]}: draws that many houses of the
 * shape (of every size, without one) and tells how many came out, why the others did not, how
 * each measure spreads and which refinements are broken, with recipes to go and look at; the
 * whole report goes to the log;
 * <li>{@code inspect [id]}: a recipe's measures and the refinements it breaks, its slices in the
 * log; without an id, the house of the last gallery nearest to whoever asks;
 * <li>{@code raise <id>}: any blueprint (a recipe, a template) raised at once beside whoever asks.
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

    /** A gallery has this many houses in a row, and no more than {@link #MAX_GALLERY} in all. */
    private static final int GALLERY_ROW = 8;
    private static final int MAX_GALLERY = 64;
    /** Houses of a gallery stand this far apart. */
    private static final int GALLERY_GAP = 3;
    /** A survey draws no more recipes than this: the server waits while it does. */
    private static final int MAX_SURVEY = 6000;

    /** The houses of the last gallery, to inspect by walking up to them. Not saved. */
    private final java.util.List<Shown> shown = new java.util.ArrayList<>();

    private record Shown(BlockPos origin, ResourceId id) {
    }

    /**
     * What was asked for: the first number (a seed, or how many), 0 for a size the seed picks, no
     * palette for the nearest village's.
     */
    private record Asked(long first, int width, int depth, int floors, int beds, Optional<String> palette) {

        long seed() {
            return first;
        }
    }

    @FunctionalInterface
    private interface Action {
        int run(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Asked asked);
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command(Supplier<Optional<ServerRuntime>> runtime) {
        var debug = new StructureDebug(runtime);
        java.util.function.ToLongFunction<CommandContext<CommandSourceStack>> now =
                ctx -> ctx.getSource().getLevel().getGameTime();
        return literal("structure")
                .then(debug.shaped(literal("house"), "seed", Long.MIN_VALUE, Long.MAX_VALUE, now, StructureDebug::build))
                .then(debug.shaped(literal("place"), "seed", Long.MIN_VALUE, Long.MAX_VALUE, now, StructureDebug::place))
                .then(debug.shaped(literal("gallery"), "count", 1, MAX_GALLERY, ctx -> GALLERY_ROW, debug::gallery))
                .then(debug.shaped(literal("survey"), "seeds", 1, MAX_SURVEY, ctx -> 4, StructureDebug::survey))
                .then(literal("inspect")
                        .executes(ctx -> debug.inspect(ctx, Optional.empty()))
                        .then(argument("id", net.minecraft.commands.arguments.IdentifierArgument.id())
                                .executes(ctx -> debug.inspect(ctx, Optional.of(id(ctx))))))
                .then(literal("raise")
                        .then(argument("id", net.minecraft.commands.arguments.IdentifierArgument.id())
                                .executes(debug::raise)));
    }

    private static ResourceId id(CommandContext<CommandSourceStack> context) {
        var id = net.minecraft.commands.arguments.IdentifierArgument.getId(context, "id");
        return ResourceId.of(id.getNamespace(), id.getPath());
    }

    /**
     * {@code name}, {@code name <first>}, {@code name <first> <width> <depth>}, then {@code <floors> <beds>}, then
     * {@code <palette>}; {@code first} is a seed or a count, {@code fallback} when it is left out.
     */
    private LiteralArgumentBuilder<CommandSourceStack> shaped(LiteralArgumentBuilder<CommandSourceStack> name, String first,
                                                              long min, long max,
                                                              java.util.function.ToLongFunction<CommandContext<CommandSourceStack>> fallback,
                                                              Action action) {
        var size = IntegerArgumentType.integer(HouseGenerator.MIN_SIZE, HouseGenerator.MAX_SIZE);
        return name
                .executes(ctx -> run(ctx, action, new Asked(fallback.applyAsLong(ctx), 0, 0, 1, 1, Optional.empty())))
                .then(argument(first, LongArgumentType.longArg(min, max))
                        .executes(ctx -> run(ctx, action, new Asked(LongArgumentType.getLong(ctx, first), 0, 0, 1, 1,
                                Optional.empty())))
                        .then(argument("width", size).then(argument("depth", size)
                                .executes(ctx -> run(ctx, action, asked(ctx, first, 1, 1, Optional.empty())))
                                .then(argument("floors", IntegerArgumentType.integer(1, HouseGenerator.MAX_FLOORS))
                                        .then(argument("beds", IntegerArgumentType.integer(1, HouseGenerator.MAX_BEDS))
                                                .executes(ctx -> run(ctx, action, asked(ctx, first,
                                                        IntegerArgumentType.getInteger(ctx, "floors"),
                                                        IntegerArgumentType.getInteger(ctx, "beds"), Optional.empty())))
                                                .then(argument("palette", StringArgumentType.word())
                                                        .executes(ctx -> run(ctx, action, asked(ctx, first,
                                                                IntegerArgumentType.getInteger(ctx, "floors"),
                                                                IntegerArgumentType.getInteger(ctx, "beds"),
                                                                Optional.of(StringArgumentType.getString(ctx, "palette")))))))))));
    }

    private static Asked asked(CommandContext<CommandSourceStack> context, String first, int floors, int beds,
                               Optional<String> palette) {
        return new Asked(LongArgumentType.getLong(context, first), IntegerArgumentType.getInteger(context, "width"),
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

    /** The palette asked for, else the nearest village's, else the default one. */
    private static String palette(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Asked asked) {
        var here = BlockPos.containing(context.getSource().getPosition());
        return asked.palette().orElseGet(() -> dimension.nearestVillage(here, NEAREST_VILLAGE_RANGE)
                .map(VillageDesigns::palette).orElse(Palettes.DEFAULT));
    }

    /** The recipes a gallery or a survey of one shape draws: one per seed, the same for both. */
    private static java.util.List<StructureRecipe> recipes(Asked asked, String palette, int seeds) {
        return Survey.recipes(HouseGenerator.TYPE, HouseGenerator.VERSION, asked.width(), asked.depth(), asked.floors(),
                asked.beds(), palette, seeds);
    }

    private int gallery(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Asked asked) {
        int count = (int) asked.first();
        var palette = palette(context, dimension, asked);
        boolean sized = asked.width() > 0;
        // Without a size each seed picks its own, as a village's brief would let it.
        var recipes = sized ? recipes(asked, palette, count) : java.util.stream.IntStream.range(0, count)
                .mapToObj(seed -> design(new Asked(seed, 0, 0, asked.floors(), asked.beds(), Optional.of(palette)), palette,
                        Long.MAX_VALUE))
                .flatMap(Optional::stream)
                .toList();
        int cellX = (sized ? asked.width() : COSY) + GALLERY_GAP;
        int cellZ = (sized ? asked.depth() : COSY) + GALLERY_GAP;
        var here = BlockPos.containing(context.getSource().getPosition());
        var level = dimension.level();
        shown.clear();
        int raised = 0;
        for (int index = 0; index < recipes.size(); index++) {
            var recipe = recipes.get(index);
            var origin = here.offset(ASIDE + (index % GALLERY_ROW) * cellX, -1, ASIDE + (index / GALLERY_ROW) * cellZ);
            if (dimension.raise(recipe.id(), origin).isEmpty()) {
                continue;
            }
            raised++;
            shown.add(new Shown(origin, recipe.id()));
            label(level, origin.offset(-1, 1, -1), recipe);
            com.devscafe.citymustgrow.common.CityMustGrow.LOG.info("gallery {}: {} at {}", index, recipe.id(),
                    origin.toShortString());
        }
        return raised == 0 ? fail(context, "no house came out")
                : reply(context, "raised %d of %d houses in %s; each has its seed on a sign, and debug structure inspect"
                        .formatted(raised, count, palette) + " tells about the nearest (ids in the log)");
    }

    /** A sign by a gallery house: its seed and its shape. */
    private static void label(net.minecraft.server.level.ServerLevel level, BlockPos pos, StructureRecipe recipe) {
        if (!level.getBlockState(pos).canBeReplaced()) {
            return;
        }
        level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.OAK_SIGN.defaultBlockState());
        if (level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign) {
            var seed = "%016x".formatted(recipe.seed());
            sign.setText(new net.minecraft.world.level.block.entity.SignText()
                    .setMessage(0, Component.literal("%dx%d %df%db".formatted(recipe.width(), recipe.depth(), recipe.floors(),
                            recipe.beds())))
                    .setMessage(1, Component.literal(recipe.palette()))
                    .setMessage(2, Component.literal(seed.substring(0, 8)))
                    .setMessage(3, Component.literal(seed.substring(8))), true);
        }
    }

    private static int survey(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Asked asked) {
        int seeds = (int) asked.first();
        var palette = palette(context, dimension, asked);
        var recipes = new java.util.ArrayList<StructureRecipe>();
        if (asked.width() > 0) {
            recipes.addAll(recipes(asked, palette, seeds));
        } else {
            // Every size the generator builds in this palette (a sloped roof wants room for its eaves).
            int least = new HouseGenerator().minSize(palette);
            for (int width = least; width <= HouseGenerator.MAX_SIZE; width++) {
                for (int depth = least; depth <= HouseGenerator.MAX_SIZE; depth++) {
                    recipes.addAll(recipes(new Asked(0, width, depth, 1, 1, Optional.empty()), palette, seeds));
                }
            }
        }
        if (recipes.size() > MAX_SURVEY) {
            return fail(context, "%d houses is more than the %d one survey draws; ask for fewer seeds or for one size"
                    .formatted(recipes.size(), MAX_SURVEY));
        }
        long start = System.nanoTime();
        var survey = Survey.of(recipes, Refinements.HOUSE);
        long millis = (System.nanoTime() - start) / 1_000_000;
        var report = survey.report();
        report.forEach(line -> com.devscafe.citymustgrow.common.CityMustGrow.LOG.info("survey: {}", line));
        var spread = survey.measures().entrySet().stream()
                .map(measure -> "  %s %s (%s to %s)".formatted(measure.getKey(), number(measure.getValue().median()),
                        number(measure.getValue().min()), number(measure.getValue().max())))
                .collect(java.util.stream.Collectors.joining("\n"));
        var broken = survey.broken().stream()
                .map(found -> "  %s broken by %d, like %s".formatted(found.rule().name(), found.count(),
                        found.examples().getFirst()))
                .collect(java.util.stream.Collectors.joining("\n"));
        reply(context, "%s in %s, %d ms\n%s\n%s\n(the whole report, with the recipes at each end, is in the log)".formatted(
                report.getFirst(), palette, millis, spread, broken.isEmpty() ? "  every refinement holds" : broken));
        return survey.built();
    }

    private static String number(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : "%.2f".formatted(value);
    }

    private int inspect(CommandContext<CommandSourceStack> context, Optional<ResourceId> asked) {
        var here = BlockPos.containing(context.getSource().getPosition());
        var id = asked.or(() -> shown.stream()
                .min(java.util.Comparator.comparingDouble(house -> house.origin().distSqr(here)))
                .map(Shown::id));
        if (id.isEmpty()) {
            return fail(context, "no gallery raised yet: give an id, or raise one with debug structure gallery");
        }
        var recipe = StructureRecipe.read(id.get());
        if (recipe.isEmpty()) {
            return fail(context, id.get() + " is no recipe of a generated structure");
        }
        var outcome = Structures.generate(recipe.get());
        if (outcome instanceof com.devscafe.citymustgrow.core.structure.Outcome.Inviable given) {
            return fail(context, "%s gives nothing: %s, %s".formatted(id.get(), given.phase(), given.reason()));
        }
        var plan = ((com.devscafe.citymustgrow.core.structure.Outcome.Built) outcome).plan();
        var measures = com.devscafe.citymustgrow.core.structure.Measures.of(plan);
        var broken = Refinements.of(recipe.get().type()).stream()
                .flatMap(rule -> rule.broken(measures).stream())
                .collect(java.util.stream.Collectors.joining("; "));
        com.devscafe.citymustgrow.common.CityMustGrow.LOG.info("{} (door to the {}):\n{}", id.get(), plan.front(),
                plan.grid().render());
        return reply(context, "%s, door to the %s\n  %s\n  %s\n(its slices are in the log)".formatted(id.get(),
                plan.front().name().toLowerCase(Locale.ROOT), measures.entrySet().stream()
                        .map(measure -> measure.getKey() + " " + number(measure.getValue()))
                        .collect(java.util.stream.Collectors.joining(", ")),
                broken.isEmpty() ? "every refinement holds" : "broken: " + broken));
    }

    private int raise(CommandContext<CommandSourceStack> context) {
        var id = id(context);
        var here = BlockPos.containing(context.getSource().getPosition());
        return runtime.get()
                .flatMap(server -> server.dimension(context.getSource().getLevel().dimension()))
                .map(dimension -> {
                    OptionalInt changed = dimension.raise(id, here.offset(ASIDE, -1, ASIDE));
                    return changed.isPresent() ? reply(context, "raised %s: %d blocks changed".formatted(id, changed.getAsInt()))
                            : fail(context, "the game cannot read " + id);
                })
                .orElseGet(() -> fail(context, "no City Must Grow data for this dimension"));
    }

    /** A house of the size asked for, or of a size the seed picks, taking no more than {@code bound} of any one material. */
    private static Optional<StructureRecipe> design(Asked asked, String palette, long bound) {
        boolean sized = asked.width() > 0;
        return Structures.design(new Brief(HouseGenerator.TYPE, asked.floors(), asked.beds(),
                sized ? asked.width() : HouseGenerator.MIN_SLOPED, sized ? asked.width() : COSY,
                sized ? asked.depth() : HouseGenerator.MIN_SLOPED, sized ? asked.depth() : COSY, palette, bound, asked.seed()));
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
