package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.network.Caravan;
import com.devscafe.citymustgrow.core.network.Neighbourhood;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug network [trade|arrive|road|befriend]}: the nearest village's place in the
 * village network (neighbours, affinity, roads, caravans on the road), and tools to make it trade,
 * receive its caravans, plan its roads or befriend its neighbours right away instead of waiting
 * for days or for friendship.
 */
public final class NetworkDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final int NEAREST_VILLAGE_RANGE = 128;

    @FunctionalInterface
    private interface VillageAction {
        int run(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village);
    }

    private final Supplier<Optional<ServerRuntime>> runtime;

    private NetworkDebug(Supplier<Optional<ServerRuntime>> runtime) {
        this.runtime = runtime;
    }

    /** The {@code network} branch of {@code /citymustgrow debug}. */
    public static LiteralArgumentBuilder<CommandSourceStack> command(Supplier<Optional<ServerRuntime>> runtime) {
        var debug = new NetworkDebug(runtime);
        return literal("network")
                .executes(ctx -> debug.withNearestVillage(ctx, NetworkDebug::show))
                .then(literal("trade").executes(ctx -> debug.withNearestVillage(ctx, NetworkDebug::trade)))
                .then(literal("arrive").executes(ctx -> debug.withNearestVillage(ctx, NetworkDebug::arrive)))
                .then(literal("road").executes(ctx -> debug.withNearestVillage(ctx, NetworkDebug::road)))
                .then(literal("befriend").executes(ctx -> debug.withNearestVillage(ctx, NetworkDebug::befriend)));
    }

    /**
     * Makes the village the best of friends with every neighbour, as if caravans had gone between
     * them for weeks: roads are planned, guards are lent and standing is shared from then on. The
     * result is the number of neighbours.
     */
    private static int befriend(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var settings = dimension.network().settings();
        var lanes = Neighbourhood.of(dimension.villages().all(), settings.neighbourRadius()).lanes().stream()
                .filter(lane -> lane.link().involves(village.id()))
                .toList();
        lanes.forEach(lane -> dimension.network().network().restoreAffinity(lane.link(), settings.maxAffinity()));
        dimension.network().store().changed();
        if (lanes.isEmpty()) {
            return fail(context, "%s has no neighbour within %d blocks".formatted(village.name(), settings.neighbourRadius()));
        }
        reply(context, "%s is at affinity %d with %s; debug network road plans its roads, debug network trade sends caravans"
                .formatted(village.name(), settings.maxAffinity(), lanes.stream()
                        .map(lane -> name(dimension, lane.link().other(village.id()))).collect(Collectors.joining(", "))));
        return lanes.size();
    }

    /** Lists the village's neighbours and caravans; the result is the number of neighbours. */
    private static int show(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var network = dimension.network().network();
        var lanes = Neighbourhood.of(dimension.villages().all(), dimension.network().settings().neighbourRadius()).lanes().stream()
                .filter(lane -> lane.link().involves(village.id()))
                .toList();
        var neighbours = lanes.stream()
                .map(lane -> "  %s: %d blocks, affinity %d, road %s, last caravan %s".formatted(
                        name(dimension, lane.link().other(village.id())), lane.distance(), network.affinity(lane.link()),
                        network.road(lane.link()).isEmpty() ? "none"
                                : network.blindRoads().contains(lane.link()) ? "planned blind" : "planned",
                        network.lastContact(lane.link()).isPresent() ? "day " + network.lastContact(lane.link()).getAsLong()
                                : "never"))
                .collect(Collectors.joining("\n"));
        var caravans = network.caravans().stream()
                .filter(caravan -> caravan.involves(village.id()))
                .map(caravan -> "  " + describe(dimension, caravan))
                .collect(Collectors.joining("\n"));
        reply(context, "%s, network day %d, %d caravans walking\nneighbours:\n%s\ncaravans:\n%s".formatted(village.name(),
                network.nextDay(), dimension.network().caravansWalking(),
                neighbours.isEmpty() ? "  none" : neighbours, caravans.isEmpty() ? "  none" : caravans));
        return lanes.size();
    }

    /** Makes the village trade now; the result is the number of caravans that set off. */
    private static int trade(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        int sent = dimension.network().tradeNow(village.id());
        var caravans = dimension.network().network().caravans().stream()
                .filter(caravan -> caravan.from().equals(village.id()))
                .map(caravan -> "  " + describe(dimension, caravan))
                .collect(Collectors.joining("\n"));
        reply(context, "%s sent %d caravans; on the road from it:\n%s".formatted(village.name(), sent,
                caravans.isEmpty() ? "  none" : caravans));
        return sent;
    }

    /** Makes the village's caravans arrive now; the result is how many did. */
    private static int arrive(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        int arrived = dimension.network().arriveNow(village.id());
        reply(context, "%d caravans to or from %s arrived; stock now %s".formatted(arrived, village.name(),
                village.stockpile().snapshot()));
        return arrived;
    }

    /** Plans the village's roads now and paves their loaded stretches; the result is the number of roads. */
    private static int road(CommandContext<CommandSourceStack> context, DimensionRuntime dimension, Village village) {
        var links = dimension.network().planRoads(village.id());
        var lines = links.stream()
                .map(link -> "  to %s: %d waypoints, %d blocks paved".formatted(name(dimension, link.other(village.id())),
                        dimension.network().network().road(link).map(road -> road.waypoints().size()).orElse(0),
                        dimension.network().paveNow(link)))
                .collect(Collectors.joining("\n"));
        reply(context, "%s planned %d roads%s".formatted(village.name(), links.size(), lines.isEmpty() ? "" : ":\n" + lines));
        return links.size();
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

    private static String describe(DimensionRuntime dimension, Caravan caravan) {
        return "%s -> %s: %s, left day %d, arrives day %d".formatted(name(dimension, caravan.from()),
                name(dimension, caravan.to()), caravan.goods(), caravan.departureDay(), caravan.arrivalDay());
    }

    private static String name(DimensionRuntime dimension, VillageId id) {
        return dimension.villages().find(id).map(Village::name).orElse("(gone)");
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
