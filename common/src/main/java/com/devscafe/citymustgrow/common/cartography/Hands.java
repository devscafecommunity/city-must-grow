package com.devscafe.citymustgrow.common.cartography;

import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.cartography.OrderDesk;
import com.devscafe.citymustgrow.core.cartography.Orders;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.HandAct;
import com.devscafe.citymustgrow.protocol.HandView;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The Cartographer's Hand on the server (decision mao-do-cartografo): a use opens the plan of the
 * village the player governs; every order is ruled against who governs it ({@link HandAccess}) and
 * what its plan allows ({@link OrderDesk}), kept, and the plan sent again; players holding the Hand
 * are kept told of the plan for the outlines on the ground; the village lays the roads ordered.
 */
public final class Hands {

    /** Players holding the Hand are told of the plan this often, and roads gain a stretch. */
    public static final int STEP_TICKS = 20;
    /** Columns of road a village lays a step. */
    static final int ROAD_COLUMNS_PER_STEP = 6;

    private final Supplier<Optional<ServerRuntime>> runtime;
    private volatile HandAccess access = HandAccess.PLACEHOLDER;
    /** The village each player last opened the plan of: the orders sent from the screen are for it. */
    private final Map<UUID, VillageId> opened = new HashMap<>();
    /** What each player holding the Hand was last told, for the outlines. */
    private final Map<UUID, HandView> told = new HashMap<>();
    /** The last proposal for each village's pinned building, while its orders and lots stay as they were. */
    private final Map<VillageId, Proposal> proposals = new HashMap<>();

    private record Proposal(Orders orders, int lots, Optional<Lot> lot) {
    }

    public Hands(Supplier<Optional<ServerRuntime>> runtime) {
        this.runtime = runtime;
    }

    /** Who governs a village: the governance port, once it is wired in. */
    public void accessBy(HandAccess governs) {
        this.access = governs;
    }

    /** Loader hook through the item: the player used the Hand. The plan sent, if they govern the village they stand in. */
    public Optional<HandView> open(ServerPlayer player) {
        var dimension = dimension(player);
        var village = dimension.flatMap(found -> found.villageAt(player.blockPosition()));
        if (village.isEmpty()) {
            player.displayClientMessage(Component.translatable("citymustgrow.hand.no_village"), true);
            return Optional.empty();
        }
        if (!access.governs(player, village.get())) {
            player.displayClientMessage(Component.translatable("citymustgrow.hand.not_governor", village.get().name()), true);
            return Optional.empty();
        }
        opened.put(player.getUUID(), village.get().id());
        var view = view(dimension.get(), village.get(), true, "").opening(true);
        ClientPayloads.send(player, view);
        return Optional.of(view);
    }

    /**
     * Loader hook: an order from the Hand's screen, for the village the player opened. Refused
     * without a word if they no longer govern it; else ruled, kept if it stands, and the plan sent
     * again with the ruling. The ruling, if the order was ruled.
     */
    public Optional<OrderDesk.Verdict> act(ServerPlayer player, HandAct act) {
        var dimension = dimension(player);
        var village = Optional.ofNullable(opened.get(player.getUUID()))
                .flatMap(id -> dimension.flatMap(found -> found.villages().find(id)));
        if (dimension.isEmpty() || village.isEmpty() || !access.governs(player, village.get())) {
            return Optional.empty();
        }
        var growth = dimension.get().growth();
        var book = growth.governed();
        var orders = book.of(village.get().id());
        var plan = new HandPlan(growth, village.get(), orders);
        var command = HandCommands.of(act, village.get().site().center().y(), plan::lotAt);
        var verdict = command.map(asked -> OrderDesk.rule(orders, asked, plan));
        verdict.filter(OrderDesk.Ruling::done).ifPresent(ruling -> book.put(village.get().id(), ruling.orders()));
        String said = verdict.map(ruling -> ruling.verdict().name()).orElse("");
        ClientPayloads.send(player, view(dimension.get(), village.get(), true, said));
        return verdict.map(OrderDesk.Ruling::verdict);
    }

    /** The plan of {@code village} as its governor sees it; {@code propose}: with where the pinned building would go. */
    public HandView view(DimensionRuntime dimension, Village village, boolean propose, String verdict) {
        var growth = dimension.growth();
        var orders = growth.governed().of(village.id());
        var plan = new HandPlan(growth, village, orders);
        return HandViews.of(plan, growth, orders, propose ? proposal(dimension, village, orders) : Optional.empty(), verdict);
    }

    private Optional<Lot> proposal(DimensionRuntime dimension, Village village, Orders orders) {
        var pinned = orders.pin().filter(pin -> pin.lot().isEmpty());
        if (pinned.isEmpty()) {
            return Optional.empty();
        }
        var known = proposals.get(village.id());
        int lots = village.plan().lots().size();
        if (known != null && known.orders().equals(orders) && known.lots() == lots) {
            return known.lot();
        }
        var lot = dimension.growth().propose(village, pinned.get().building());
        proposals.put(village.id(), new Proposal(orders, lots, lot));
        return lot;
    }

    /** Server tick: every {@link #STEP_TICKS}, the outlines of the players holding the Hand, and the roads. */
    public void tick(MinecraftServer server) {
        if (server.getTickCount() % STEP_TICKS != 0) {
            return;
        }
        runtime.get().ifPresent(running -> running.dimensions().forEach(dimension -> {
            tellHolders(dimension);
            layRoads(dimension);
        }));
    }

    /** Players holding the Hand in a village they govern are sent its plan when it changes; one who stops, an empty plan once. */
    private void tellHolders(DimensionRuntime dimension) {
        var seen = new HashSet<UUID>();
        for (var player : dimension.level().players()) {
            if (!CartographersHandItem.holds(player)) {
                continue;
            }
            seen.add(player.getUUID());
            var view = dimension.villageAt(player.blockPosition())
                    .filter(village -> access.governs(player, village))
                    .map(village -> view(dimension, village, true, ""))
                    .orElse(HandView.NONE);
            if (!view.equals(told.get(player.getUUID()))) {
                ClientPayloads.send(player, view);
                told.put(player.getUUID(), view);
            }
        }
        for (var player : dimension.level().players()) {
            if (!seen.contains(player.getUUID()) && told.remove(player.getUUID()) != null) {
                ClientPayloads.send(player, HandView.NONE);
            }
        }
    }

    /** Each village with roads ordered lays a stretch of the first (a scheduler step; GameTests call it too). */
    public void layRoads(DimensionRuntime dimension) {
        var book = dimension.growth().governed();
        for (var village : dimension.villages().all()) {
            var orders = book.of(village.id());
            if (orders.roads().isEmpty()) {
                continue;
            }
            var road = orders.roads().getFirst();
            var columns = road.columns();
            int gone = 0;
            for (int i = road.laid(); i < columns.size() && gone < ROAD_COLUMNS_PER_STEP; i++) {
                if (RoadLaying.lay(dimension.level(), columns.get(i)) == RoadLaying.Result.LATER) {
                    break;
                }
                gone++;
            }
            if (gone > 0) {
                book.put(village.id(), orders.roadAdvanced(0, gone));
            }
        }
    }

    /** The player left: nothing is kept of them. */
    public void forget(UUID player) {
        opened.remove(player);
        told.remove(player);
    }

    private Optional<DimensionRuntime> dimension(ServerPlayer player) {
        return runtime.get().flatMap(server -> server.dimension(player.level().dimension()));
    }
}
