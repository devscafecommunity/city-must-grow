package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.Kingdoms;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.sim.PopulationGrowth;
import com.devscafe.citymustgrow.core.sim.StandardSystems;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug village ...}: the nearest village made into what a test needs, without
 * waiting for it to get there.
 *
 * <ul>
 * <li>{@code level <n>}: its level, up or down (what a level it loses had opened stays built, and
 * it rises again by itself if it has what the next level asks);
 * <li>{@code population <n>}: the people it counts (the villagers in the world are not touched);
 * <li>{@code construct <building> [free]}: it starts a building of that kind now, whatever its
 * level, its needs and its librarian say; with {@code free} it is given what the building costs;
 * <li>{@code finish}: the work under way is done at once, and ends as a builder would end it;
 * <li>{@code abandon}: the work under way is given up, what was not built refunded;
 * <li>{@code demolish [force]}: it takes down the building whoever asks stands in (one it built);
 * with {@code force}, even if whoever sleeps there has no other bed;
 * <li>{@code crown}: it rises to a capital and is crowned, if its line has no capital;
 * <li>{@code wall [<level>]}: its whole wall and the stairs up to it raised at once, for nothing;
 * with a level, in the style of a village of that level (3 a palisade, 4 cobblestone, 5 and up
 * stone bricks), which the wall then keeps whatever the village's level;
 * <li>{@code wall remove}: its wall taken down at once, and of its own level's style again;
 * <li>{@code stock clear}: its stock is emptied;
 * <li>{@code remove}: the village is forgotten (its blocks stay).
 * </ul>
 */
public final class VillageDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final int NEAREST_VILLAGE_RANGE = 128;
    /** People listed by {@code debug village census}. */
    private static final int CENSUS_LINES = 20;
    private static final int MAX_POPULATION = 10_000;

    @FunctionalInterface
    private interface VillageAction {
        int run(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village);
    }

    private final Supplier<Optional<ServerRuntime>> runtime;
    private final Supplier<WorldContent> content;

    private VillageDebug(Supplier<Optional<ServerRuntime>> runtime, Supplier<WorldContent> content) {
        this.runtime = runtime;
        this.content = content;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command(Supplier<Optional<ServerRuntime>> runtime,
                                                                     Supplier<WorldContent> content) {
        var debug = new VillageDebug(runtime, content);
        return literal("village")
                .executes(ctx -> debug.withNearestVillage(ctx, VillageDebug::show))
                .then(literal("level").then(argument("level", IntegerArgumentType.integer(VillageLevel.HAMLET))
                        .executes(ctx -> debug.withNearestVillage(ctx, VillageDebug::level))))
                .then(literal("population").then(argument("people", IntegerArgumentType.integer(0, MAX_POPULATION))
                        .executes(ctx -> debug.withNearestVillage(ctx, VillageDebug::population))))
                .then(literal("construct").then(argument("building", IdentifierArgument.id())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(content.get().buildings().stream()
                                .map(type -> type.id().toString()), builder))
                        .executes(ctx -> debug.withNearestVillage(ctx, (c, dimension, village) -> construct(c, dimension, village, false)))
                        .then(literal("free").executes(ctx -> debug.withNearestVillage(ctx,
                                (c, dimension, village) -> construct(c, dimension, village, true))))))
                .then(literal("finish").executes(ctx -> debug.withNearestVillage(ctx, VillageDebug::finish)))
                .then(literal("abandon").executes(ctx -> debug.withNearestVillage(ctx, VillageDebug::abandon)))
                .then(literal("demolish")
                        .executes(ctx -> debug.withNearestVillage(ctx, (c, dimension, village) -> demolish(c, dimension, village, false)))
                        .then(literal("force").executes(ctx -> debug.withNearestVillage(ctx,
                                (c, dimension, village) -> demolish(c, dimension, village, true)))))
                .then(literal("crown").executes(ctx -> debug.withNearestVillage(ctx, VillageDebug::crown)))
                .then(literal("wall")
                        .executes(ctx -> debug.withNearestVillage(ctx,
                                (c, dimension, village) -> wall(c, dimension, village, java.util.OptionalInt.empty())))
                        .then(argument("level", IntegerArgumentType.integer(VillageLevel.HAMLET))
                                .executes(ctx -> debug.withNearestVillage(ctx, (c, dimension, village) -> wall(c, dimension,
                                        village, java.util.OptionalInt.of(IntegerArgumentType.getInteger(c, "level"))))))
                        .then(literal("remove").executes(ctx -> debug.withNearestVillage(ctx, VillageDebug::removeWall))))
                .then(literal("stock").then(literal("clear")
                        .executes(ctx -> debug.withNearestVillage(ctx, VillageDebug::clearStock))))
                .then(literal("census").executes(ctx -> debug.withNearestVillage(ctx, debug::census)))
                .then(literal("room").then(argument("width", IntegerArgumentType.integer(1, 64))
                        .then(argument("depth", IntegerArgumentType.integer(1, 64))
                                .executes(ctx -> debug.withNearestVillage(ctx, VillageDebug::room)))))
                .then(literal("remove").executes(ctx -> debug.withNearestVillage(ctx, VillageDebug::remove)));
    }

    /**
     * Debug: the village's people and why it grows or not ({@code why population}), after
     * reconciling its census with the villagers around.
     */
    private int census(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var report = dimension.census().reconcile(village);
        var growth = new PopulationGrowth(content.get().economy().diet(), StandardSystems.RESERVE_DAYS,
                StandardSystems.BIRTH_CHANCE);
        var outlook = growth.outlook(village);
        reply(context, ("%s: %d people (%d with no villager yet, %d serving), %d remembered; now: %s. Births today: up to %d"
                + " (free beds %d, couples at most %d, food for %d people over %d days%s)").formatted(
                village.name(), village.population(), village.census().unbound().size(), village.census().serving().size(),
                village.census().people().size(), report, outlook.most(), outlook.freeBeds(), outlook.couples(),
                outlook.fedPeople(), StandardSystems.RESERVE_DAYS, outlook.rationing() ? ", rationing: none" : ""));
        long day = village.day();
        var census = village.census();
        // Offices held (the Work tab's numbers) and idle grown-ups with no office at all: the
        // walled-town bug (Miner 6, Woodcutter 9, Farmer 14, everyone else idle) shows here.
        var offices = census.livingPeople().stream().filter(Inhabitant::serving)
                .collect(java.util.stream.Collectors.groupingBy(person -> person.office().orElseThrow().path(),
                        java.util.TreeMap::new, java.util.stream.Collectors.counting()));
        long idle = census.livingPeople().stream().filter(person -> person.adult(day) && !person.serving()).count();
        reply(context, "  offices: %s, idle grown-ups with no office: %d".formatted(offices, idle));
        census.livingPeople().stream().limit(CENSUS_LINES).forEach(person -> reply(context, "  %s%s%s%s%s".formatted(
                person.fullName(),
                person.adult(day) ? "" : " (child)",
                person.office().map(office -> ", serving as " + office.path()
                        + person.trade().map(trade -> " (was " + trade.path() + ")").orElse("")).orElse(""),
                person.parents().isEmpty() ? "" : ", child of " + person.parents().stream()
                        .map(parent -> census.find(parent).map(Inhabitant::fullName).orElse("?"))
                        .collect(java.util.stream.Collectors.joining(" and ")),
                person.spouse().flatMap(census::find).map(spouse -> ", married to " + spouse.given()).orElse(""))));
        return village.population();
    }

    private static int show(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var book = dimension.network().network().colonies();
        var kingdom = book.capitalOf(village.id())
                .map(capital -> capital.equals(village.id()) ? "the capital of a kingdom of %d".formatted(
                        Kingdoms.size(village, dimension.villages(), book))
                        : "of the kingdom of " + dimension.villages().find(capital).map(Village::name).orElse("(gone)"))
                .orElse("of no kingdom");
        var fortune = village.life().fortune();
        return reply(context, ("%s: level %d of %d (peak %d), %s (%d days short of its level, %d hard), %d people in %d beds,"
                + " prosperity %d, %s, %d buildings, work %s").formatted(
                village.name(), village.level(), dimension.growth().topLevel(), village.peakLevel(),
                dimension.growth().condition(village).key(), fortune.shortDays(), fortune.hardDays(), village.population(),
                village.homes(), dimension.growth().prosperity(village), kingdom, village.plan().lots().size(),
                work(dimension, village)));
    }

    private static String work(DimensionRuntime dimension, Village village) {
        return village.construction()
                .map(site -> "%s%s (%d%%)".formatted(site.demolition() ? "taking down " : site.repair() ? "repairing "
                        : site.replaces().isPresent() ? "improving into " : "", site.lot().building(),
                        dimension.constructionProgress(village).orElse(0)))
                .orElse("none");
    }

    private static int level(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        int asked = IntegerArgumentType.getInteger(context, "level");
        int top = dimension.growth().topLevel();
        if (asked > top) {
            return fail(context, "the highest level is " + top);
        }
        int was = village.level();
        village.setLevel(asked);
        dimension.villages().save(village);
        // A village made a capital is crowned as one that rose to it.
        dimension.crown(village);
        return reply(context, "%s is of level %d (was %d)".formatted(village.name(), asked, was));
    }

    private static int population(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        int asked = IntegerArgumentType.getInteger(context, "people");
        int was = village.population();
        if (asked > was) {
            village.growPopulation(asked - was);
        } else if (asked < was) {
            village.shrinkPopulation(was - asked);
        }
        dimension.villages().save(village);
        return reply(context, "%s counts %d people (was %d, %d beds); the villagers in the world follow with a player near".formatted(
                village.name(), asked, was, village.homes()));
    }

    private static int construct(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village,
                                 boolean free) {
        var id = IdentifierArgument.getId(context, "building");
        var building = ResourceId.of(id.getNamespace(), id.getPath());
        var attempt = dimension.growth().force(village, building, free);
        if (attempt.isEmpty()) {
            return fail(context, "no building " + building + " (debug content lists what the data pack has)");
        }
        var message = "%s: %s %s -> %s".formatted(village.name(), attempt.get().building(), attempt.get().template(),
                attempt.get().outcome().name().toLowerCase(Locale.ROOT));
        return attempt.get().outcome() == Outcome.STARTED ? reply(context, message) : fail(context, message
                + " (stock " + village.stockpile().snapshot() + ")");
    }

    /**
     * Debug: why a building of this size finds no lot on the village's land, as counts of the
     * places tried by the first reason each was refused ({@link LotPlanner#whyNoRoom}).
     */
    private static int room(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        int width = IntegerArgumentType.getInteger(context, "width");
        int depth = IntegerArgumentType.getInteger(context, "depth");
        var why = com.devscafe.citymustgrow.common.building.VillageAvenues.planner(context.getSource().getLevel()).whyNoRoom(ResourceId.parse("citymustgrow:room"), width, depth,
                dimension.growth().lands().of(village), village.plan(), new LevelTerrain(context.getSource().getLevel()));
        var places = why.values().stream().mapToLong(Long::longValue).sum();
        return reply(context, "%s, a %dx%d lot: %d places on its land; %s".formatted(village.name(), width, depth, places,
                why.entrySet().stream().map(entry -> entry.getKey() + " " + entry.getValue()).collect(Collectors.joining(", "))));
    }

    private static int finish(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var building = village.construction().map(site -> site.lot().building());
        var placed = dimension.physicalWork().finishNow(village);
        if (placed.isEmpty()) {
            return fail(context, village.name() + " has no work under way (or its blueprint cannot be read)");
        }
        return reply(context, "%s finished its %s: %d steps done at once".formatted(village.name(),
                building.map(Object::toString).orElse("work"), placed.getAsInt()));
    }

    private static int wall(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village,
                            java.util.OptionalInt asLevel) {
        var raised = dimension.physicalWork().raiseWallNow(village, asLevel);
        dimension.villages().save(village);
        if (raised.style().isEmpty()) {
            return fail(context, "a village of level %d has no wall: the palisade comes at level %d".formatted(
                    asLevel.orElse(village.level()), VillageLevel.TOWN));
        }
        var style = raised.style().get().name().toLowerCase(Locale.ROOT);
        if (raised.columns() == 0) {
            return fail(context, "%s has nowhere to raise a %s wall (%d columns of its ring are water)".formatted(
                    village.name(), style, raised.water()));
        }
        return reply(context, "%s raised its %s wall%s: %d columns, %d steps of stairs, %d of battlements, %d towers and gatehouses%s%s"
                .formatted(village.name(), style,
                asLevel.isPresent() ? " (as a village of level %d; it keeps this style whatever its level)".formatted(
                        asLevel.getAsInt()) : "",
                raised.columns(), raised.steps(), raised.battlements(), raised.pieces(),
                raised.water() > 0 ? ", %d columns of water left open".formatted(raised.water()) : "",
                raised.left() > 0 ? "; %d columns left (someone stands there, or something is in the way)".formatted(
                        raised.left()) : ""));
    }

    private static int removeWall(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        int down = dimension.physicalWork().razeWallNow(village);
        dimension.villages().save(village);
        return down > 0 ? reply(context, "%s took its wall down: %d columns; its builder raises it again if it needs one"
                .formatted(village.name(), down))
                : fail(context, village.name() + " has no wall of its own to take down");
    }

    private static int abandon(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var refund = dimension.abandonWork(village);
        return refund.isPresent() ? reply(context, "%s gave up its work; refunded %s".formatted(village.name(), refund.get()))
                : fail(context, village.name() + " has no work under way");
    }

    private static int demolish(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village,
                                boolean force) {
        var here = BlockPos.containing(context.getSource().getPosition());
        var lot = village.plan().lots().stream()
                .filter(found -> here.getX() >= found.origin().x() && here.getX() <= found.maxX()
                        && here.getZ() >= found.origin().z() && here.getZ() <= found.maxZ())
                .findFirst();
        if (lot.isEmpty()) {
            return fail(context, "stand in the building to take down: no lot of %s here".formatted(village.name()));
        }
        var outcome = dimension.demolish(village, lot.get(), force);
        if (outcome.isEmpty()) {
            return fail(context, "%s did not build the %s here: it does not know what it is made of".formatted(village.name(),
                    lot.get().building()));
        }
        return outcome.get() == Outcome.STARTED
                ? reply(context, "%s takes down its %s (debug village finish ends it now)".formatted(village.name(),
                        lot.get().building()))
                : fail(context, "%s cannot take down its %s: %s (%d people, %d beds; demolish force takes it down anyway)"
                        .formatted(village.name(), lot.get().building(), outcome.get().name().toLowerCase(Locale.ROOT),
                                village.population(), village.homes()));
    }

    private static int crown(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var book = dimension.network().network().colonies();
        var capital = book.capitalOf(village.id());
        if (capital.isPresent()) {
            return fail(context, capital.get().equals(village.id()) ? village.name() + " is a capital already"
                    : "%s is of the kingdom of %s".formatted(village.name(),
                            dimension.villages().find(capital.get()).map(Village::name).orElse("(gone)")));
        }
        village.setLevel(Math.max(village.level(), VillageLevel.CAPITAL));
        dimension.villages().save(village);
        dimension.crown(village);
        return reply(context, "%s is the capital of a kingdom of %d".formatted(village.name(),
                Kingdoms.size(village, dimension.villages(), book)));
    }

    private static int clearStock(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var had = village.stockpile().snapshot();
        had.forEach(village.stockpile()::withdrawUpTo);
        dimension.villages().save(village);
        return reply(context, "%s has nothing in stock (had %s)".formatted(village.name(), had.entrySet().stream()
                .map(entry -> entry.getValue() + " " + entry.getKey().path()).collect(Collectors.joining(", "))));
    }

    private static int remove(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        dimension.forget(village);
        return reply(context, village.name() + " is forgotten; its blocks stay, and a scan may find it again");
    }

    private int withNearestVillage(CommandContext<CommandSourceStack> context, VillageAction action) {
        var pos = BlockPos.containing(context.getSource().getPosition());
        return runtime.get()
                .flatMap(server -> server.dimension(context.getSource().getLevel().dimension()))
                .map(dimension -> dimension.nearestVillage(pos, NEAREST_VILLAGE_RANGE)
                        .map(village -> action.run(context, dimension, village))
                        .orElseGet(() -> fail(context, "no village within " + NEAREST_VILLAGE_RANGE + " blocks")))
                .orElseGet(() -> fail(context, "City Must Grow is not running in this dimension"));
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
