package com.devscafe.citymustgrow.common.arms;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

/**
 * A javelin (decision armas-e-maos §2): held back like a trident and thrown on release, one off the
 * stack; it is picked up again where it lands.
 */
public final class JavelinItem extends Item {

    /** Ticks it must be held back before it flies. */
    public static final int WIND_UP = 10;
    /** How fast it leaves the hand (the trident's is 2.5). */
    public static final float POWER = 2.2f;
    private static final int FOREVER = 72_000;

    private final float damage;

    public JavelinItem(Properties properties, float damage) {
        super(properties);
        this.damage = damage;
    }

    /** What a javelin that hits deals. */
    public float damage() {
        return damage;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.TRIDENT;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return FOREVER;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int left) {
        if (!(entity instanceof Player player) || getUseDuration(stack, entity) - left < WIND_UP) {
            return false;
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        if (level instanceof ServerLevel server) {
            var thrown = Projectile.spawnProjectileFromRotation((world, owner, item) -> new ThrownJavelin(world, owner, item, damage),
                    server, stack.consumeAndReturn(1, player), player, 0f, POWER, 1f);
            if (player.hasInfiniteMaterials()) {
                thrown.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            }
            level.playSound(null, thrown, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1f, 1.2f);
        }
        return true;
    }
}
