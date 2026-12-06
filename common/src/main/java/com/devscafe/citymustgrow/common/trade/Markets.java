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
import com.devscafe.citymustgrow.common.storehouse.LevelStorehouse;
import com.devscafe.citymustgrow.core.app.MarketDemand;
import com.devscafe.citymustgrow.core.app.MarketService;
import com.devscafe.citymustgrow.core.app.StorehouseKeeper;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.port.StorehouseTakes;
import com.devscafe.citymustgrow.core.trade.MarketTerms;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.MarketOrder;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Entry points to the village markets, shown on the client's market screen. A player opens the
 * market of a village at its stalls: sneak + use, not holding a block, on a job site block (the
 * lectern, the composter, the smithing table...) within the village opens it with that
 * profession's goods first. Sneak + use on an adult villager does the same with the villager's
 * profession, and a plain use on the village's merchant opens it too; plain uses of blocks and
 * villagers keep their vanilla behaviour. Operators can also open the nearest one by command. The
 * village's warehouse chest is its stock, not a shop: goods taken from it unpaid are theft.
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

    /** Loader hook: {@code PASS} unless this use opened a market (then vanilla must not act). */
    public InteractionResult onEntityUse(Player player, InteractionHand hand, Entity target) {
        if (target instanceof Actor merchant && player instanceof ServerPlayer trader) {
            return fromMerchant(trader, hand, merchant);
        }
        if (!(player instanceof ServerPlayer trader) || !(target instanceof Villager villager)
                || !asksForMarket(trader, hand, villager)) {
            return InteractionResult.PASS;
        }
        var profession = villager.getVillagerData().profession().unwrapKey()
                .filter(key -> !key.equals(VillagerProfession.NONE) && !key.equals(VillagerProfession.NITWIT))
                .map(key -> ResourceId.of(key.identifier().getNamespace(), key.identifier().getPath()))
                .orElse(NO_STALL);
        return nearestVillage(trader.level(), villager.blockPosition(), VILLAGER_RANGE)
                .<InteractionResult>map(village -> {
                    open(trader, village, profession, anchor(villager.position(), VILLAGER_REACH));
                    return InteractionResult.SUCCESS;
                })
                .orElse(InteractionResult.PASS);
    }

    /**
     * Loader hook for players using a block: sneak + use on a village's job site block, not holding a
     * block (sneaking players place blocks against others), opens its market at that stall.
     * {@code PASS} otherwise (then vanilla acts as usual).
     */
    public InteractionResult onBlockUse(Player player, InteractionHand hand, BlockPos pos) {
        if (!(player instanceof ServerPlayer trader) || hand != InteractionHand.MAIN_HAND || !trader.isShiftKeyDown()
                || trader.isSpectator() || trader.getMainHandItem().getItem() instanceof BlockItem) {
            return InteractionResult.PASS;
        }
        var profession = stallAt(trader.level(), pos);
        if (profession.isEmpty()) {
            return InteractionResult.PASS;
        }
        return nearestVillage(trader.level(), pos, VILLAGER_RANGE)
                .<InteractionResult>map(village -> {
                    open(trader, village, profession.get(), anchor(Vec3.atCenterOf(pos), VILLAGER_REACH));
                    return InteractionResult.SUCCESS;
                })
                .orElse(InteractionResult.PASS);
    }

    /** The profession whose job site this block is, if it is one: a stall of the village market. */
    public static Optional<ResourceId> stallAt(ServerLevel level, BlockPos pos) {
        return PoiTypes.forState(level.getBlockState(pos))
                .flatMap(poi -> BuiltInRegistries.VILLAGER_PROFESSION.listElements()
                        .filter(profession -> profession.value().heldJobSite().test(poi))
                        .findFirst())
                .map(profession -> profession.key().identifier())
                .map(id -> ResourceId.of(id.getNamespace(), id.getPath()));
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
        if (hand != InteractionHand.MAIN_HAND || trader.isSpectator()
                || merchant.persona().filter(LevelMerchants.MERCHANT::equals).isEmpty()) {
            return InteractionResult.PASS;
        }
        VillagesSavedData villages = trader.level().getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        return merchant.village().flatMap(villages::find)
                .<InteractionResult>map(village -> {
                    open(trader, village, LevelMerchants.MERCHANT, anchor(merchant.position(), VILLAGER_REACH));
                    return InteractionResult.SUCCESS;
                })
                .orElse(InteractionResult.PASS);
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
        var warehouses = new StorehouseKeeper(villages, new LevelStorehouse(level), takes(level));
        return new MarketService(villages, new AuditedLedger(ledger(level), auditLog(level)), level::getGameTime, prices::market, warehouses::settle,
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
                .orElse(0L);
    }

    /** Materials for the village's next building it cannot afford yet, from its last growth decision. */
    private Map<MaterialKey, Long> materialsWanted(ServerLevel level, Village village) {
        return runtime.get()
                .flatMap(server -> server.dimension(level.dimension()))
                .map(dimension -> dimension.growth().materialsWanted(village.id()))
                .orElse(Map.of());
    }

    /**
     * What happens to players who took goods from a warehouse chest (R4.10): a player carrying
     * emeralds pays for them as if bought over the counter, as far as the emeralds go
     * ({@link MarketService#taken}); what is left unpaid is theft, on the village's books. They are
     * told either way.
     */
    public StorehouseTakes takes(ServerLevel level) {
        return (village, takers, goods) -> takers.forEach(taker -> {
            var player = level.getPlayerByUUID(taker) instanceof ServerPlayer online ? online : null;
            var purse = player == null ? null : new PlayerPurse(player);
            long budget = purse == null ? 0 : purse.count(Items.EMERALD);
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
        });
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

    private static boolean asksForMarket(ServerPlayer player, InteractionHand hand, Villager villager) {
        return hand == InteractionHand.MAIN_HAND && player.isShiftKeyDown() && !player.isSpectator() && !villager.isBaby();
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
