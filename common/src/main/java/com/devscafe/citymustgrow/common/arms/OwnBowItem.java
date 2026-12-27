package com.devscafe.citymustgrow.common.arms;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * A fletcher's bow (decision arco-e-flecheiro, phase 1): its draw and power come from the stave's
 * wood ({@code core.bow.Fletchery}) instead of being fixed, the way {@code LongbowItem}'s are. The
 * rest is the vanilla bow's, like {@code LongbowItem}.
 */
public final class OwnBowItem extends BowItem {

    private static final float WEAKEST = 0.1f;

    private final float power;
    private final int drawTicks;

    public OwnBowItem(Properties properties, float power, int drawTicks) {
        super(properties);
        this.power = power;
        this.drawTicks = drawTicks;
    }

    /** How drawn the bow is after {@code ticks}: the vanilla bow's curve, stretched to its own draw. */
    public float draw(int ticks) {
        float f = ticks / (float) drawTicks;
        return Math.min(1f, (f * f + f * 2f) / 3f);
    }

    @Override
    public boolean releaseUsing(ItemStack bow, Level level, LivingEntity entity, int left) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        var arrows = player.getProjectile(bow);
        if (arrows.isEmpty()) {
            return false;
        }
        float drawn = draw(getUseDuration(bow, entity) - left);
        if (drawn < WEAKEST) {
            return false;
        }
        List<ItemStack> shots = draw(bow, arrows, player);
        if (level instanceof ServerLevel server && !shots.isEmpty()) {
            shoot(server, player, player.getUsedItemHand(), bow, shots, drawn * power, 1f, drawn == 1f, null);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1f,
                1f / (level.getRandom().nextFloat() * 0.4f + 1.2f) + drawn * 0.5f);
        player.awardStat(Stats.ITEM_USED.get(this));
        return true;
    }
}
