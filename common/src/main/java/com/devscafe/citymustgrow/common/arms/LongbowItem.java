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
 * The longbow (decision armas-e-maos §2): a bow that takes half as long again to draw (1.5 s) and
 * sends the arrow a fifth faster. The rest is the vanilla bow's.
 */
public final class LongbowItem extends BowItem {

    /** Ticks a full draw takes (the bow's is 20). */
    public static final int DRAW_TICKS = 30;
    /** How fast a fully drawn arrow leaves it (the bow's is 3). */
    public static final float POWER = 3.6f;
    private static final float WEAKEST = 0.1f;

    public LongbowItem(Properties properties) {
        super(properties);
    }

    /** How drawn the bow is after {@code ticks}: the bow's curve, stretched to the longer draw. */
    public static float draw(int ticks) {
        float f = ticks / (float) DRAW_TICKS;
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
            shoot(server, player, player.getUsedItemHand(), bow, shots, drawn * POWER, 1f, drawn == 1f, null);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1f,
                1f / (level.getRandom().nextFloat() * 0.4f + 1.2f) + drawn * 0.5f);
        player.awardStat(Stats.ITEM_USED.get(this));
        return true;
    }
}
