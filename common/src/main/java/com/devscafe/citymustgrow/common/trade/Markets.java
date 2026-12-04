package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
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
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Entry points to the village markets. Sneak + use on an adult villager opens the market of the
 * village it lives in (plain use keeps vanilla trading); operators can also open the nearest one
 * by command. Each loader forwards its entity-interaction event to {@link #onEntityUse}.
 *
 * <p>Services are built per request: all market state lives in SavedData, so they are cheap and
 * always see the latest prices, villages and standings.
 */
public final class Markets {

    /** A villager trades for the village whose center is within this many blocks. */
    public static final int VILLAGER_RANGE = 64;
    /** The market screen closes when the player walks this far from the villager. */
    private static final double VILLAGER_REACH = 8;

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
        return nearestVillage(trader.level(), villager.blockPosition(), VILLAGER_RANGE)
                .<InteractionResult>map(village -> {
                    open(trader, village, who -> villager.isAlive() && who.distanceToSqr(villager) <= VILLAGER_REACH * VILLAGER_REACH);
                    return InteractionResult.SUCCESS;
                })
                .orElse(InteractionResult.PASS);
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
                    open(trader, village, who -> merchant.isAlive()
                            && who.distanceToSqr(merchant) <= VILLAGER_REACH * VILLAGER_REACH);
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
                    open(player, village, who -> who.position().closerThan(centerPos, range));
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
        return new MarketService(villages, ledger(level), level::getGameTime, prices::market, warehouses::settle,
                (village, item) -> MarketDemand.of(village, item, materialsWanted(level, village),
                        content.get().economy().diet(), new LevelItemGroups()),
                (village, trader) -> alliedPoints(level, village, trader));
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
     * What happens to players who took goods from a warehouse chest without paying: theft, on the
     * village's books ({@link MarketService#theft}), and they are told so.
     */
    public StorehouseTakes takes(ServerLevel level) {
        return (village, takers, goods) -> takers.forEach(taker -> {
            long worth = service(level).theft(village, new TraderId(taker), goods);
            if (worth > 0 && level.getPlayerByUUID(taker) instanceof ServerPlayer player) {
                player.displayClientMessage(Component.literal(village.name() + " saw you take goods worth " + worth
                        + " emeralds from its warehouse without paying: it will not buy from you for now"), true);
            }
        });
    }

    public static MarketSavedData ledger(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(MarketSavedData.TYPE);
    }

    private static boolean asksForMarket(ServerPlayer player, InteractionHand hand, Villager villager) {
        return hand == InteractionHand.MAIN_HAND && player.isShiftKeyDown() && !player.isSpectator() && !villager.isBaby();
    }

    private void open(ServerPlayer player, Village village, Predicate<Player> inReach) {
        var level = player.level();
        var session = new MarketSession(level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE), village.id(),
                service(level), new TraderId(player.getUUID()));
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> MarketMenu.create(id, inventory, player, session, inReach),
                Component.literal(village.name() + " market")));
    }
}
