package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.common.world.LandscapeClassifier;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * {@code /citymustgrow debug ...}: operator tools to inspect the simulation.
 *
 * <p>Server-side only, so every message is a literal component (vanilla clients have no
 * translation keys for this mod). Commands that act on a dimension use the source's one, so
 * {@code /execute in <dimension> run citymustgrow debug ...} works as expected.
 */
public final class DebugCommand {

    /** Debug-founded villages start with a couple of settlers so growth can be observed. */
    private static final int STARTING_POPULATION = 2;
    private static final String PREFIX = "[City Must Grow] ";
    private static final int MAX_LOT_SIZE = 32;
    /** Debug commands act on the closest village within this many blocks of the source. */
    private static final int NEAREST_VILLAGE_RANGE = 128;
    private static final ResourceId DEBUG_BUILDING = ResourceId.of("citymustgrow", "debug");

    private static final float NORMAL_TICK_RATE = 20;
    /** Far past vanilla's 10000: the server simply runs as fast as it can. */
    private static final double MAX_ULTRA_RATE = 1e12;
    /**
     * The highest tick rate handed to the game: past a billion the nanoseconds per tick round to 0
     * and the server divides by zero (playtest crash). Above it the game sprints instead.
     */
    static final float MAX_TICK_RATE = 1_000_000;
    private final Supplier<Optional<ServerRuntime>> runtime;
    private final Supplier<WorldContent> content;
    /** When ultra tick was turned on: the server's tick count and the clock, to tell the real rate. */
    private int ultraFromTick;
    private long ultraFromNanos;

    private DebugCommand(Supplier<Optional<ServerRuntime>> runtime, Supplier<WorldContent> content) {
        this.runtime = runtime;
        this.content = content;
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                Supplier<Optional<ServerRuntime>> runtime, Supplier<WorldContent> content) {
        var command = new DebugCommand(runtime, content);
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug")
                        .executes(ctx -> command.run(ctx, command::summary))
                        .then(literal("villages").executes(ctx -> command.run(ctx, command::villages)))
                        .then(literal("content").executes(command::content))
                        .then(literal("scan").executes(ctx -> command.inDimension(ctx, command::scan)))
                        .then(literal("plan")
                                .then(argument("width", IntegerArgumentType.integer(1, MAX_LOT_SIZE))
                                        .then(argument("depth", IntegerArgumentType.integer(1, MAX_LOT_SIZE))
                                                .executes(ctx -> command.inDimension(ctx, command::plan)))))
                        .then(literal("lots").executes(ctx -> command.inDimension(ctx, command::lots)))
                        .then(literal("needs").executes(ctx -> command.inDimension(ctx, GrowthDebug::needs)))
                        .then(literal("grow").executes(ctx -> command.inDimension(ctx, GrowthDebug::grow))
                                .then(literal("why").executes(ctx -> command.inDimension(ctx, GrowthDebug::why))))
                        .then(NetworkDebug.command(runtime))
                        .then(ColonyDebug.command(runtime))
                        .then(StructureDebug.command(runtime))
                        .then(IsolationDebug.command())
                        .then(IsolationDebug.seedMap())
                        .then(VillageDebug.command(runtime, content))
                        .then(OrdersDebug.command(runtime))
                        .then(literal("give")
                                .then(argument("item", IdentifierArgument.id())
                                        .then(argument("amount", IntegerArgumentType.integer(1))
                                                .executes(ctx -> command.inDimension(ctx, command::give)))))
                        .then(literal("build")
                                .then(argument("template", IdentifierArgument.id())
                                        .executes(ctx -> command.inDimension(ctx, command::build))))
                        .then(literal("ultratick")
                                .then(argument("rate", DoubleArgumentType.doubleArg(1, MAX_ULTRA_RATE))
                                        .executes(ctx -> command.run(ctx, (c, server) -> command.ultraTick(c, server,
                                                DoubleArgumentType.getDouble(c, "rate")))))
                                .then(literal("status").executes(ctx -> command.run(ctx, command::ultraStatus)))
                                .then(literal("off").executes(ctx -> command.run(ctx, (c, server) -> command.ultraTick(c, server, 0)))))
                        .then(literal("fastgrowth")
                                .then(literal("on").executes(ctx -> command.run(ctx, (c, server) -> command.fastGrowth(c, server, true))))
                                .then(literal("off").executes(ctx -> command.run(ctx, (c, server) -> command.fastGrowth(c, server, false))))
                                .then(literal("status").executes(ctx -> command.run(ctx, command::fastGrowthStatus))))
                        .then(literal("found")
                                .then(argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> command.inDimension(ctx, command::found))))));
        DefenseDebug.register(dispatcher, runtime);
    }

    @FunctionalInterface
    private interface ServerAction {
        int run(CommandContext<CommandSourceStack> context, ServerRuntime runtime);
    }

    @FunctionalInterface
    private interface DimensionAction {
        int run(CommandContext<CommandSourceStack> context, DimensionRuntime dimension);
    }

    private int run(CommandContext<CommandSourceStack> context, ServerAction action) {
        return runtime.get()
                .map(server -> action.run(context, server))
                .orElseGet(() -> fail(context, "City Must Grow is not running on this server"));
    }

    private int inDimension(CommandContext<CommandSourceStack> context, DimensionAction action) {
        return run(context, (ctx, server) -> server.dimension(ctx.getSource().getLevel().dimension())
                .map(dimension -> action.run(ctx, dimension))
                .orElseGet(() -> fail(ctx, "no City Must Grow data for this dimension")));
    }

    private int summary(CommandContext<CommandSourceStack> context, ServerRuntime server) {
        var tick = server.lastTick();
        var perDimension = server.dimensions().stream()
                .map(dimension -> dimension.level().dimension().identifier() + "=" + dimension.villages().all().size()
                        + " (" + dimension.physicalWork().activeWorkers() + " working)")
                .collect(Collectors.joining(", "));
        return reply(context, ("villages: %s | last tick: jobs=%d pending=%d time=%dus | budget=%dus "
                + "(backs off when ticks are slow) | deferred turns=%d").formatted(perDimension, tick.jobsRun(),
                tick.jobsPending(), tick.elapsedNanos() / 1_000, server.currentBudgetNanos() / 1_000,
                server.deferredJobs()));
    }

    private int villages(CommandContext<CommandSourceStack> context, ServerRuntime server) {
        var lines = server.dimensions().stream()
                .flatMap(dimension -> dimension.villages().all().stream()
                        .map(village -> dimension.level().dimension().identifier() + " " + describe(village)))
                .collect(Collectors.joining("\n"));
        return reply(context, lines.isEmpty() ? "no villages yet" : lines);
    }

    /** Lists the loaded data pack content; the command result is the number of active rules. */
    private int content(CommandContext<CommandSourceStack> context) {
        var loaded = content.get();
        var jobs = loaded.economy().jobs().stream()
                .map(job -> job.job() + " w=" + job.weight())
                .collect(Collectors.joining(", "));
        var rules = loaded.rules().rules().stream()
                .map(rule -> rule.id() + " p=" + rule.priority())
                .collect(Collectors.joining(", "));
        reply(context, "jobs: [%s] foods: %s rules: [%s]".formatted(jobs, loaded.economy().diet().nutrition(), rules));
        return loaded.rules().rules().size();
    }

    private int scan(CommandContext<CommandSourceStack> context, DimensionRuntime dimension) {
        List<Village> found = dimension.detectAround(List.of(sourcePos(context)));
        var names = found.stream().map(DebugCommand::describe).collect(Collectors.joining("\n"));
        return reply(context, found.isEmpty() ? "scan found no new village" : "detected " + names);
    }

    private int found(CommandContext<CommandSourceStack> context, DimensionRuntime dimension) {
        var pos = sourcePos(context);
        var site = VillageSite.at(SettlementScanner.position(pos),
                LandscapeClassifier.classify(dimension.level().getBiome(pos)));
        var village = dimension.founder().found(new VillageId(UUID.randomUUID()), site,
                StringArgumentType.getString(context, "name"));
        village.growPopulation(STARTING_POPULATION);
        village.updateHomes(SettlementScanner.homesAround(dimension.level(), pos));
        // A forced village starts like one found in the world: with its founding stock.
        content.get().founding().forEach((item, amount) -> {
            if (amount > 0) {
                village.stockpile().deposit(item, amount);
            }
        });
        dimension.villages().save(village);
        return reply(context, "founded " + describe(village));
    }

    /**
     * Debug ultra tick: the game itself runs at {@code rate} ticks a second, past vanilla's 10000
     * cap on {@code /tick rate}, up to {@link #MAX_TICK_RATE}; above that it sprints like
     * {@code /tick sprint}, as fast as the machine can go, until turned off. Everything speeds up
     * together (day, crops, mobs, the mod's villages); how fast it really goes depends on how long
     * a tick takes on this machine: {@code ultratick status} tells. Off (or rate 0): 20 ticks a second.
     */
    private int ultraTick(CommandContext<CommandSourceStack> context, ServerRuntime runtime, double rate) {
        boolean on = rate > 0;
        runtime.ultraTick(on);
        var server = context.getSource().getServer();
        var ticks = server.tickRateManager();
        boolean sprint = rate > MAX_TICK_RATE;
        ticks.setTickRate(on ? (float) Math.min(rate, MAX_TICK_RATE) : NORMAL_TICK_RATE);
        if (sprint) {
            ticks.requestGameToSprint(Integer.MAX_VALUE);
        } else if (ticks.isSprinting()) {
            ticks.stopSprinting();
        }
        ultraFromTick = server.getTickCount();
        ultraFromNanos = System.nanoTime();
        if (!on) {
            return reply(context, "ultra tick off: 20 ticks/s");
        }
        var speed = sprint ? "sprinting (as fast as the server can)" : Long.toString(Math.round(rate)) + " ticks/s";
        return reply(context, "ultra tick: the game runs at %s; /citymustgrow debug ultratick status shows the real rate"
                .formatted(speed));
    }

    /** The rate the game really runs at since ultra tick was set, and what limits it. */
    private int ultraStatus(CommandContext<CommandSourceStack> context, ServerRuntime runtime) {
        var server = context.getSource().getServer();
        double seconds = Math.max(1e-3, (System.nanoTime() - ultraFromNanos) / 1e9);
        double real = (server.getTickCount() - ultraFromTick) / seconds;
        double mspt = server.getAverageTickTimeNanos() / 1e6;
        var ticks = server.tickRateManager();
        String asked = ticks.isSprinting() ? "sprint" : Long.toString(Math.round(ticks.tickrate()));
        return reply(context, ("asked %s ticks/s, running %.0f ticks/s (x%.1f), a tick takes %.2f ms "
                + "(at most ~%.0f ticks/s on this machine), a day passes in %.0f s").formatted(asked, real,
                real / NORMAL_TICK_RATE, mspt, 1000 / Math.max(0.01, mspt), 24_000 / Math.max(1, real)));
    }

    /**
     * Debug fast growth: villages near a player get what they need in their chest as they need it,
     * and start their next building as soon as one is done. Runs on game ticks, so ultra tick
     * speeds it up too. Not saved.
     */
    private int fastGrowth(CommandContext<CommandSourceStack> context, ServerRuntime runtime, boolean on) {
        runtime.fastGrowth(on);
        return reply(context, on ? "fast growth on: villages near players get what they need and never stop growing"
                + " (ultratick speeds it up)" : "fast growth off");
    }

    private int fastGrowthStatus(CommandContext<CommandSourceStack> context, ServerRuntime runtime) {
        if (!runtime.fastGrowth()) {
            return fail(context, "fast growth is off");
        }
        var lines = runtime.dimensions().stream()
                .map(dimension -> "%s: %d goods supplied, %d buildings started".formatted(
                        dimension.level().dimension().identifier(), dimension.fastGrowth().supplied(),
                        dimension.fastGrowth().started()))
                .collect(Collectors.joining("\n"));
        return reply(context, "fast growth on" + (runtime.ultraTick() ? " (with ultra tick)" : "") + "\n" + lines);
    }

    private int plan(CommandContext<CommandSourceStack> context, DimensionRuntime dimension) {
        int width = IntegerArgumentType.getInteger(context, "width");
        int depth = IntegerArgumentType.getInteger(context, "depth");
        return withNearestVillage(context, dimension, village -> dimension.reserveLot(village, DEBUG_BUILDING, width, depth)
                .map(lot -> {
                    outline(dimension.level(), lot);
                    return reply(context, "reserved lot %dx%d at %d %d %d in %s".formatted(lot.width(), lot.depth(),
                            lot.origin().x(), lot.origin().y(), lot.origin().z(), village.name()));
                })
                .orElseGet(() -> fail(context, "no room for a %dx%d lot around %s".formatted(width, depth, village.name()))));
    }

    private int lots(CommandContext<CommandSourceStack> context, DimensionRuntime dimension) {
        return withNearestVillage(context, dimension, village -> {
            var lots = village.plan().lots();
            lots.forEach(lot -> outline(dimension.level(), lot));
            var lines = lots.stream()
                    .map(lot -> "%s %dx%d at %d %d %d".formatted(lot.building(), lot.width(), lot.depth(),
                            lot.origin().x(), lot.origin().y(), lot.origin().z()))
                    .collect(Collectors.joining("\n"));
            reply(context, village.name() + ": " + (lots.isEmpty() ? "no lots planned" : "\n" + lines));
            return lots.size();
        });
    }

    /** Puts goods in the nearest village's stock, as if its workers had brought them. */
    private int give(CommandContext<CommandSourceStack> context, DimensionRuntime dimension) {
        var item = IdentifierArgument.getId(context, "item");
        int amount = IntegerArgumentType.getInteger(context, "amount");
        return withNearestVillage(context, dimension, village -> {
            village.stockpile().deposit(ResourceId.of(item.getNamespace(), item.getPath()), amount);
            dimension.villages().save(village);
            return reply(context, "gave %d %s to %s".formatted(amount, item, village.name()));
        });
    }

    /** Starts building a structure template (e.g. a vanilla village house) in the nearest village. */
    private int build(CommandContext<CommandSourceStack> context, DimensionRuntime dimension) {
        var template = IdentifierArgument.getId(context, "template");
        var blueprint = ResourceId.of(template.getNamespace(), template.getPath());
        return withNearestVillage(context, dimension, village -> dimension.startConstruction(village, blueprint)
                .map(outcome -> outcome == ConstructionService.Outcome.STARTED
                        ? reply(context, "%s starts building %s (cost %s)".formatted(village.name(), template,
                                dimension.costOf(blueprint).orElseThrow()))
                        : fail(context, "%s cannot build %s: %s (cost %s, stock %s)".formatted(village.name(), template,
                                outcome.name().toLowerCase(Locale.ROOT), dimension.costOf(blueprint).orElseThrow(),
                                village.stockpile().snapshot())))
                .orElseGet(() -> fail(context, "no structure template " + template)));
    }

    private int withNearestVillage(CommandContext<CommandSourceStack> context, DimensionRuntime dimension,
                                   ToIntFunction<Village> action) {
        return dimension.nearestVillage(sourcePos(context), NEAREST_VILLAGE_RANGE)
                .map(action::applyAsInt)
                .orElseGet(() -> fail(context, "no village within " + NEAREST_VILLAGE_RANGE + " blocks"));
    }

    /** Shows the lot's border with particles, just above its levelled ground. */
    private static void outline(ServerLevel level, Lot lot) {
        double y = lot.origin().y() + 1.2;
        IntStream.rangeClosed(lot.origin().x(), lot.maxX()).forEach(x -> {
            spark(level, x, y, lot.origin().z());
            spark(level, x, y, lot.maxZ());
        });
        IntStream.rangeClosed(lot.origin().z(), lot.maxZ()).forEach(z -> {
            spark(level, lot.origin().x(), y, z);
            spark(level, lot.maxX(), y, z);
        });
    }

    private static void spark(ServerLevel level, int x, double y, int z) {
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x + 0.5, y, z + 0.5, 2, 0.1, 0.1, 0.1, 0.0);
    }

    private static BlockPos sourcePos(CommandContext<CommandSourceStack> context) {
        return BlockPos.containing(context.getSource().getPosition());
    }

    private static String describe(Village village) {
        var center = village.site().center();
        return "%s (%s) %s @ %d %d %d pop=%d/%d day=%d jobs=%s priorities=%s storehouse=%s building=%s stock=%s".formatted(
                village.name(), village.id().toString().substring(0, 8),
                village.site().landscape().name().toLowerCase(Locale.ROOT),
                center.x(), center.y(), center.z(), village.population(), village.homes(),
                village.simulatedUntil() / VillageSimulator.TICKS_PER_DAY,
                village.workforce().assignments(), priorities(village), storehouse(village), building(village),
                village.stockpile().snapshot());
    }

    private static String building(Village village) {
        return village.construction()
                .map(site -> "%s at %d %d %d step %d".formatted(site.blueprint(), site.lot().origin().x(),
                        site.lot().origin().y(), site.lot().origin().z(), site.stepsDone()))
                .orElse("none");
    }

    private static String storehouse(Village village) {
        return village.storehouse()
                .map(storehouse -> storehouse.chest().x() + " " + storehouse.chest().y() + " " + storehouse.chest().z())
                .orElse("none");
    }

    private static String priorities(Village village) {
        return village.policies().jobModifiers().entrySet().stream()
                .map(e -> e.getKey() + " x" + e.getValue().factor() + " until day " + e.getValue().expiresOnDay())
                .collect(Collectors.joining(", ", "[", "]"));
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
