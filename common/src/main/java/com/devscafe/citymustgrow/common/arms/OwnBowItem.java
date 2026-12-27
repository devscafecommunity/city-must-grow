package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.BowComponent;
import com.devscafe.citymustgrow.core.bow.BowStats;
import com.devscafe.citymustgrow.core.bow.Fletchery;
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
 * A fletcher's bow (decision arco-e-flecheiro, phases 1 and 2): its draw and power come from the
 * stave's wood ({@code core.bow.Fletchery}) instead of being fixed, the way {@code LongbowItem}'s
 * are. A stack that carries its own {@link BowComponent} (strung and worked to a quality, decision
 * section 8) answers to that instead of the item's own baseline wood-only stats; one that does not
 * (a bare {@code /give}, an old save) answers to the baseline, as phase 1 shipped it. The rest is
 * the vanilla bow's, like {@code LongbowItem}.
 */
public final class OwnBowItem extends BowItem {

    private static final float WEAKEST = 0.1f;

    private final BowStats baseline;

    public OwnBowItem(Properties properties, BowStats baseline) {
        super(properties);
        this.baseline = baseline;
    }

    /** What this stack draws and shoots as: its own string and quality where it has them, the stave alone otherwise. */
    public BowStats stats(ItemStack stack) {
        var arming = stack.get(BowComponent.get());
        if (arming == null) {
            return baseline;
        }
        var wood = Bowyers.current().wood(arming.wood());
        var string = Bowyers.current().string(arming.string());
        var quality = Armouries.current().quality(arming.quality());
        if (wood.isEmpty() || string.isEmpty() || quality.isEmpty()) {
            return baseline;
        }
        return Fletchery.combine(wood.get(), string.get(), quality.get());
    }

    /** How drawn the bow is after {@code ticks}: the vanilla bow's curve, stretched to its own draw. */
    public float draw(int ticks, ItemStack stack) {
        float f = ticks / (float) stats(stack).drawTicks();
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
        float drawn = draw(getUseDuration(bow, entity) - left, bow);
        if (drawn < WEAKEST) {
            return false;
        }
        List<ItemStack> shots = draw(bow, arrows, player);
        if (level instanceof ServerLevel server && !shots.isEmpty()) {
            shoot(server, player, player.getUsedItemHand(), bow, shots, drawn * stats(bow).power(), 1f, drawn == 1f, null);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1f,
                1f / (level.getRandom().nextFloat() * 0.4f + 1.2f) + drawn * 0.5f);
        player.awardStat(Stats.ITEM_USED.get(this));
        return true;
    }
}
