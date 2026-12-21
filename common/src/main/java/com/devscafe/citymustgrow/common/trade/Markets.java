package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.trade.Deal;
import com.devscafe.citymustgrow.core.trade.OrderLimiter;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.app.MarketDemand;
import com.devscafe.citymustgrow.core.app.MarketService;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.trade.MarketTerms;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.MarketOrder;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Entry points to the village markets, shown on the client's market screen. A village trades at
 * its trading desk or its merchant (a villager working at the desk, once it built its market) or, while it has none, at its board
 * ({@code VillageBoardBlock}, through the book opened there); its villagers do not trade on their
 * own (decision villagers-oficios-e-governacao §5 and §6). Operators can also open the nearest
 * market by command. The village's warehouse chest is its stock, not a shop: goods taken from it
 * unpaid are theft.
 *
 * <p>Services are built per request: all market state lives in SavedData, so they are cheap and
 * always see the latest prices, villages and standings. Who has which market open is kept here
 * ({@link #onOrder}, {@link #onClose}), and forgotten when they leave.
 */
public final class Markets {

    /** A villager trades for the village whose center is within this many blocks. */
    public static final int VILLAGER_RANGE = 64;
    /** The market screen closes when the player walks this far from the villager or stall. */
    private static final double VILLAGER_REACH = 8;
    /** The stall of a market opened away from any: no goods come first. */
    static final ResourceId NO_STALL = ResourceId.parse("citymustgrow:none");

    /** The market each player has open; weak, so a player who leaves is forgotten. */
    private final Map<ServerPlayer, MarketCounter> open = new WeakHashMap<>();

    private OrderLimiter limiter = new OrderLimiter(OrderLimiter.DEFAULT);
    private final Supplier<Optional<ServerRuntime>> runtime;
    private final MarketPrices prices;
    private final Supplier<WorldContent> content;

    public Markets(Supplier<Optional<ServerRuntime>> runtime, MarketPrices prices, Supplier<WorldContent> content) {
        this.runtime = runtime;
        this.prices = prices;
        this.content = content;
    }

    /** Loader hook: {@code PASS} unless this use opened a market (a use on a merchant, a villager at a trading desk; then vanilla must not act). */
    public InteractionResult onEntityUse(Player player, InteractionHand hand, Entity target) {
        if (target instanceof Actor merchant && isMerchant(merchant) && player instanceof ServerPlayer trader) {
            return fromMerchant(trader, hand, merchant);
        }
        return InteractionResult.PASS;
    }

    /** Whether the village trades at a merchant of its own (it built its market), not at its board. */
    public static boolean hasMerchant(Village village) {
        return LevelMerchants.stall(village).isPresent();
    }

    /**
     * Opens the market of the village at its board {@code at}, usable while the player stays by it;
     * false (nothing opened) if the village has a merchant, whose stall is where it trades.
     */
    public boolean openAtBoard(ServerPlayer player, Village village, BlockPos at) {
        if (hasMerchant(village)) {
            return false;
        }
        open(player, village, NO_STALL, anchor(Vec3.atCenterOf(at), VILLAGER_REACH));
        return true;
    }

    /** Loader hook: the player asks for a trade at the market they have open. */
    public void onOrder(ServerPlayer player, MarketOrder order) {
        var counter = open.get(player);
        if (counter == null || !counter.open()) {
            onClose(player);
            ClientPayloads.send(player, MarketOffer.CLOSED);
            return;
        }
        var trader = new TraderId(player.getUUID());
        var notice = limiter.allow(trader, player.level().getGameTime())
                ? counter.order(order)
                : MarketCounter.refusal(Deal.Status.RATE_LIMITED, order.item());
        // Trading teaches (decision ficha-do-jogador): every emerald that changed hands.
        com.devscafe.citymustgrow.common.sheet.Sheets.practise(player, com.devscafe.citymustgrow.core.progression.Practice.TRADED_EMERALD,
                notice.emeralds());
        // Goods sold far from where they are made teach Trade once more (decision comercios).
        counter.landscape().ifPresent(landscape -> com.devscafe.citymustgrow.common.commerce.Commerce.sold(player, landscape,
                notice.key(), notice.item(), notice.emeralds()));
        ClientPayloads.send(player, counter.offer(notice));
    }

    /** Replaces the click-rate limit on market orders (tests drive far more orders than a player would). */
    public void limitOrders(OrderLimiter.Rate rate) {
        limiter = new OrderLimiter(rate);
    }

    /** Loader hook: the player closed the market screen. */
    public void onClose(ServerPlayer player) {
        open.remove(player);
        limiter.forget(new TraderId(player.getUUID()));
    }

    /** What the player's open market shows right now, if they have one open (tests and commands). */
    public Optional<MarketOffer> showing(ServerPlayer player) {
        return Optional.ofNullable(open.get(player)).map(counter -> counter.offer(MarketOffer.Notice.NONE));
    }

    /** A village's merchant (Phase 4) opens its market on a plain use: no sneaking, it is what it is there for. */
    private InteractionResult fromMerchant(ServerPlayer trader, InteractionHand hand, Actor merchant) {
        if (hand != InteractionHand.MAIN_HAND || trader.isSpectator() || merchant.child()) {
            return InteractionResult.PASS;
        }
        return villageOf(trader.level(), merchant.blockPosition())
                .<InteractionResult>map(village -> {
                    open(trader, village, LevelMerchants.MERCHANT, anchor(merchant.position(), VILLAGER_REACH));
                    return InteractionResult.SUCCESS;
                })
                .orElse(InteractionResult.PASS);
    }

    /** Whether the villager is a merchant: it works at a trading desk. */
    public static boolean isMerchant(Actor villager) {
        return villager.townsfolk() && villager.getVillagerData().profession().is(TradingDeskBlocks.PROFESSION_KEY);
    }

    /** Opens the market of {@code village} at its trading desk {@code at}, usable while the player stays by it. */
    public void openAtDesk(ServerPlayer player, Village village, BlockPos at) {
        open(player, village, LevelMerchants.MERCHANT, anchor(Vec3.atCenterOf(at), VILLAGER_REACH));
    }

    /** The village whose land {@code pos} is on or, before its land is drawn, whose center is near. */
    private Optional<Village> villageOf(ServerLevel level, BlockPos pos) {
        return runtime.get().flatMap(server -> server.dimension(level.dimension())).flatMap(dimension -> dimension.boardVillage(pos));
    }

    /** Opens the market of the village nearest to the player, usable while they stay within {@code range} of its center. */
    public boolean openNearest(ServerPlayer player, int range) {
        return nearestVillage(player.level(), player.blockPosition(), range)
                .map(village -> {
                    var center = village.site().center();
                    var centerPos = Vec3.atCenterOf(new BlockPos(center.x(), center.y(), center.z()));
                    open(player, village, NO_STALL, anchor(centerPos, range));
                    return true;
                })
                .orElse(false);
    }

    public Optional<Village> nearestVillage(ServerLevel level, BlockPos pos, int range) {
        return runtime.get()
                .flatMap(server -> server.dimension(level.dimension()))
                .flatMap(dimension -> dimension.nearestVillage(pos, range));
    }

    public MarketService service(ServerLevel level) {
        VillagesSavedData villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        return new MarketService(villages, new AuditedLedger(ledger(level), auditLog(level)), level::getGameTime, prices::market,
                (village, item) -> MarketDemand.of(village, item, materialsWanted(level, village),
                        content.get().economy().diet(), new LevelItemGroups()),
                (village, trader) -> alliedPoints(level, village, trader))
                .withInterest((village, item) -> MarketDemand.interest(village, item, materialsWanted(level, village),
                        content.get().economy().diet(), new LevelItemGroups(), prices.rarity(item)));
    }

    /**
     * The share ({@code allied_standing_basis_points}) of the trader's standing with this village's
     * allies (affinity of at least {@code road_affinity}): good names and thieves are known among friends.
     */
    private long alliedPoints(ServerLevel level, Village village, TraderId trader) {
        var settings = content.get().network();
        var ledger = ledger(level);
        long today = level.getGameTime() / GameTime.TICKS_PER_DAY;
        return runtime.get()
                .flatMap(server -> server.dimension(level.dimension()))
                .map(dimension -> {
                    var network = dimension.network();
                    VillagesSavedData villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
                    long points = villages.all().stream()
                            .filter(other -> !other.id().equals(village.id()))
                            .filter(other -> network.affinity(village.id(), other.id()) >= settings.roadAffinity())
                            .mapToLong(other -> ledger.standing(other.id(), trader).settle(today).points())
                            .sum();
                    return points * settings.alliedStandingBasisPoints() / MarketTerms.WHOLE;
                })
                .orElse(0L) + skill(level, trader);
    }

    /**
     * The trader's own price perks (decision ficha-do-jogador §4), as the standing points that would
     * earn that bonus: added to their name, so still within the market's bonus cap.
     */
    private long skill(ServerLevel level, TraderId trader) {
        return (long) com.devscafe.citymustgrow.common.sheet.Sheets.modifier(level, trader.value(),
                com.devscafe.citymustgrow.core.progression.Effect.PRICE) * prices.market().terms().emeraldsPerBonusBasisPoint();
    }

    /** Materials for the village's next building it cannot afford yet, from its last growth decision. */
    private Map<MaterialKey, Long> materialsWanted(ServerLevel level, Village village) {
        return runtime.get()
                .flatMap(server -> server.dimension(level.dimension()))
                .map(dimension -> dimension.growth().materialsWanted(village.id()))
                .orElse(Map.of());
    }

    /**
     * What happens to a player who took goods from a village chest (R4.10): a player carrying
     * emeralds pays for them as if bought over the counter, as far as the emeralds go
     * ({@link MarketService#taken}); what is left unpaid is theft, on the village's books. They are
     * told either way.
     */
    public void taken(ServerLevel level, Village village, UUID taker, Map<ResourceId, Long> goods) {
        var player = level.getPlayerByUUID(taker) instanceof ServerPlayer online ? online : null;
        var purse = player == null ? null : new PlayerPurse(player);
        // Emeralds they just took out of the treasury do not pay for anything.
        long budget = purse == null ? 0
                : Math.max(0, purse.count(Items.EMERALD) - goods.getOrDefault(com.devscafe.citymustgrow.core.trade.Market.CURRENCY, 0L));
        var taken = service(level).taken(village, new TraderId(taker), goods, budget);
        if (purse != null && taken.paid() > 0) {
            purse.take(Items.EMERALD, taken.paid());
        }
        if (player == null) {
            return;
        }
        if (taken.stolenWorth() > 0) {
            player.displayClientMessage(Component.translatable("citymustgrow.market.stolen", village.name(),
                    taken.stolenWorth()).withStyle(ChatFormatting.RED), true);
        } else if (taken.paid() > 0) {
            player.displayClientMessage(Component.translatable("citymustgrow.market.paid_for_taken", taken.paid(),
                    village.name()).withStyle(ChatFormatting.GREEN), true);
        }
    }

    /** Players who hurt a village's villagers or golems lose standing with it (R4.9). */
    public LevelGrievances grievances(ServerLevel level) {
        return new LevelGrievances(level, level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE), () -> service(level));
    }

    /** The operators' trade file of this world (R4.4). */
    public static TradeAuditLog auditLog(ServerLevel level) {
        return new TradeAuditLog(level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("citymustgrow").resolve("trades.log"));
    }

    public static MarketSavedData ledger(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(MarketSavedData.TYPE);
    }

    private void open(ServerPlayer player, Village village, ResourceId stall, MarketOffer.Anchor anchor) {
        var level = player.level();
        var session = new MarketSession(level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE), village.id(),
                service(level), new TraderId(player.getUUID()));
        var counter = new MarketCounter(player, session, stall, prices.stall(stall), anchor);
        open.put(player, counter);
        ClientPayloads.send(player, counter.offer(MarketOffer.Notice.NONE));
    }

    private static MarketOffer.Anchor anchor(Vec3 at, double reach) {
        return new MarketOffer.Anchor(at.x, at.y, at.z, reach);
    }
}
