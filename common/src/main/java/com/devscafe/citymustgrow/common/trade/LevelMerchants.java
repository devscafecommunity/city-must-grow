package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

/**
 * Market posts: a village that built its market ({@code citymustgrow:market}) has a trading desk
 * there ({@link TradingDeskBlocks}), and one of its villagers takes the merchant's job at it, the
 * vanilla way. Using the desk or the merchant opens the village's market ({@link Markets}).
 * Checked now and then (scheduler job): a desk that is gone is set again, only where a player is
 * near and with {@code mob_griefing} on.
 */
public final class LevelMerchants {

    public static final ResourceId MARKET = ResourceId.parse("citymustgrow:market");
    public static final ResourceId MERCHANT = ResourceId.parse("citymustgrow:merchant");
    /** A desk this close to the market's middle serves it. */
    private static final int LOOK_AROUND = 4;

    private final ServerLevel level;
    private final VillageRepository villages;

    public LevelMerchants(ServerLevel level, VillageRepository villages) {
        this.level = level;
        this.villages = villages;
    }

    /** Scheduler job. */
    public void keep() {
        if (!TradingDeskBlocks.bound()) {
            return;
        }
        villages.all().forEach(village -> market(village).ifPresent(lot -> furnish(village, lot)));
    }

    /** Where the village's market is: the middle of its built market lot. */
    public static Optional<BlockPos> stall(Village village) {
        return market(village).map(LevelMerchants::middle);
    }

    private static Optional<Lot> market(Village village) {
        var underway = village.underway();
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(MARKET))
                .filter(lot -> underway.map(building -> !building.equals(lot)).orElse(true))
                .findFirst();
    }

    /** The trading desk serving the market whose middle is {@code stall}, if one stands there. */
    public Optional<BlockPos> desk(BlockPos stall) {
        return BlockPos.betweenClosedStream(stall.offset(-LOOK_AROUND, -1, -LOOK_AROUND), stall.offset(LOOK_AROUND, 1, LOOK_AROUND))
                .filter(pos -> level.isLoaded(pos) && level.getBlockState(pos).is(TradingDeskBlocks.block()))
                .map(BlockPos::immutable)
                .min(Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(stall)).thenComparing(BlockPos::asLong));
    }

    private void furnish(Village village, Lot lot) {
        var stall = middle(lot);
        if (!level.isPositionEntityTicking(stall)) {
            return;
        }
        // The merchants of before were actors: the villager at the desk takes over.
        level.getEntitiesOfClass(Actor.class, new AABB(stall).inflate(24),
                        actor -> actor.village().filter(village.id()::equals).isPresent()
                                && actor.persona().filter(MERCHANT::equals).isPresent())
                .forEach(Actor::discard);
        if (desk(stall).isPresent() || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return;
        }
        BlockPos.betweenClosedStream(new BlockPos(lot.origin().x(), stall.getY() - 1, lot.origin().z()),
                        new BlockPos(lot.maxX(), stall.getY() + 1, lot.maxZ()))
                .map(BlockPos::immutable)
                .filter(this::free)
                .min(Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(stall)).thenComparing(BlockPos::asLong))
                .ifPresent(pos -> level.setBlockAndUpdate(pos, TradingDeskBlocks.block().defaultBlockState()));
    }

    private boolean free(BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    private static BlockPos middle(Lot lot) {
        return new BlockPos(lot.origin().x() + lot.width() / 2, lot.origin().y() + 1, lot.origin().z() + lot.depth() / 2);
    }
}
