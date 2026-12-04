package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.common.storehouse.LevelStorehouse;
import com.devscafe.citymustgrow.core.app.MarketService;
import com.devscafe.citymustgrow.core.app.StorehouseKeeper;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Village;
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

    public Markets(Supplier<Optional<ServerRuntime>> runtime, MarketPrices prices) {
        this.runtime = runtime;
        this.prices = prices;
    }

    /** Loader hook: {@code PASS} unless this use opened a market (then vanilla must not act). */
    public InteractionResult onEntityUse(Player player, InteractionHand hand, Entity target) {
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
        var warehouses = new StorehouseKeeper(villages, new LevelStorehouse(level));
        return new MarketService(villages, ledger(level), level::getGameTime, prices::market, warehouses::settle);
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
