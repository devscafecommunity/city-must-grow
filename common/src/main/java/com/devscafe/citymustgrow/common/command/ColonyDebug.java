package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug colonize [state|why|sites|force]} (R2.37): where the nearest village
 * is in colonization, why it may not search, the site it proposes and the ones it ruled out, and a
 * way to make it start a search now. {@code here <name>} founds a colony of the nearest village
 * where the source stands, at once.
 */
public final class ColonyDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final int NEAREST_VILLAGE_RANGE = 128;

    @FunctionalInterface
    private interface VillageAction {
        int run(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village);
    }

    private final Supplier<Optional<ServerRuntime>> runtime;

    private ColonyDebug(Supplier<Optional<ServerRuntime>> runtime) {
        this.runtime = runtime;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command(Supplier<Optional<ServerRuntime>> runtime) {
        var debug = new ColonyDebug(runtime);
        return literal("colonize")
                .executes(ctx -> debug.withNearestVillage(ctx, ColonyDebug::state))
                .then(literal("state").executes(ctx -> debug.withNearestVillage(ctx, ColonyDebug::state)))
                .then(literal("why").executes(ctx -> debug.withNearestVillage(ctx, ColonyDebug::why)))
                .then(literal("sites").executes(ctx -> debug.withNearestVillage(ctx, ColonyDebug::sites)))
                .then(literal("force").executes(ctx -> debug.withNearestVillage(ctx, ColonyDebug::force)))
                .then(literal("here").then(net.minecraft.commands.Commands.argument("name",
                                com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                        .executes(debug::here)));
    }

    /** A colony founded by {@code here} looks this far for the village that founds it. */
    private static final int PARENT_RANGE = 2048;
    /** Nearer than this to its parent it would be the same village. */
    private static final int MIN_APART = 16;
    private static final int SETTLERS = 2;

    /**
     * Founds a village where the source stands as a colony of the nearest village, at once: no
     * search, no expedition, no caravan of settlers. It is of its parent's line (and kingdom) from
     * then on. Villages nearer each other than the configured merge distance are joined later.
     */
    private int here(CommandContext<CommandSourceStack> context) {
        var pos = BlockPos.containing(context.getSource().getPosition());
        var name = com.mojang.brigadier.arguments.StringArgumentType.getString(context, "name");
        return runtime.get()
                .flatMap(server -> server.dimension(context.getSource().getLevel().dimension()))
                .map(dimension -> dimension.nearestVillage(pos, PARENT_RANGE)
                        .map(parent -> {
                            var at = com.devscafe.citymustgrow.common.world.SettlementScanner.position(pos);
                            if (parent.site().center().horizontalDistanceSquared(at) < (long) MIN_APART * MIN_APART) {
                                return fail(context, "too near %s: stand at least %d blocks from its center".formatted(
                                        parent.name(), MIN_APART));
                            }
                            var book = dimension.network().network().colonies();
                            if (book.lineage(parent.id()).isEmpty()) {
                                book.enroll(parent.id());
                            }
                            var site = com.devscafe.citymustgrow.core.village.VillageSite.at(at,
                                    com.devscafe.citymustgrow.common.world.LandscapeClassifier.classify(
                                            dimension.level().getBiome(pos)));
                            var colony = dimension.founder().found(
                                    new com.devscafe.citymustgrow.core.village.VillageId(java.util.UUID.randomUUID()), site, name);
                            colony.growPopulation(SETTLERS);
                            colony.updateHomes(com.devscafe.citymustgrow.common.world.SettlementScanner.homesAround(
                                    dimension.level(), pos));
                            dimension.villages().save(colony);
                            var line = book.adopt(colony.id(), parent.id());
                            dimension.network().store().changed();
                            return reply(context, "founded %s, a colony of %s (generation %d); %s has %d colonies".formatted(
                                    colony.name(), parent.name(), line.generation(), parent.name(),
                                    book.coloniesOf(parent.id()).size()));
                        })
                        .orElseGet(() -> fail(context, "no village within " + PARENT_RANGE + " blocks to found it")))
                .orElseGet(() -> fail(context, "City Must Grow is not running in this dimension"));
    }

    private static int state(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var colony = dimension.colony();
        if (colony == null) {
            return fail(context, "colonization only runs in the overworld");
        }
        var book = dimension.network().network().colonies();
        var lineage = book.lineage(village.id())
                .map(line -> "generation %d, line of %s, %d villages".formatted(line.generation(),
                        dimension.villages().find(line.root()).map(Village::name).orElse("(gone)"), book.members(line.root())))
                .orElse("no line");
        return reply(context, "%s: %s (%s); %d colonies in the world".formatted(village.name(), colony.phase(village),
                lineage, book.colonies()));
    }

    private static int why(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var colony = dimension.colony();
        if (colony == null) {
            return fail(context, "colonization only runs in the overworld");
        }
        return reply(context, "%s: %s".formatted(village.name(), colony.verdict(village)));
    }

    private static int sites(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var colony = dimension.colony();
        if (colony == null) {
            return fail(context, "colonization only runs in the overworld");
        }
        var proposal = colony.proposal(village).map(site -> "proposes %s (%s, score %d)".formatted(site.center(),
                site.landscape(), site.score())).orElse("no site proposed");
        var rejected = colony.rejectedSites(village).stream().map(Object::toString).collect(Collectors.joining(", "));
        return reply(context, "%s %s; ruled out: %s".formatted(village.name(), proposal, rejected.isEmpty() ? "none" : rejected));
    }

    private static int force(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var colony = dimension.colony();
        if (colony == null) {
            return fail(context, "colonization only runs in the overworld");
        }
        return colony.force(village) ? reply(context, village.name() + " starts looking for a site now")
                : fail(context, village.name() + " cannot start: colonization is off, or it already has a process");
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
