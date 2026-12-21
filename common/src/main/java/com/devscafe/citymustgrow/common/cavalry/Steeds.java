package com.devscafe.citymustgrow.common.cavalry;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Steed;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The horses of mounted troops (decision arvores-de-tropas §11): vanilla horses, tamed, saddled, in
 * the armor their troop rides them in, owned by their soldier and tagged as a troop's steed. Their
 * saddle and armor never drop, nobody else rides them, and they never despawn.
 */
public final class Steeds {

    /** The tag (vanilla entity tags, saved with it) every troop horse carries. */
    public static final String TAG = "citymustgrow.troop_steed";
    /** A warhorse's own numbers, not vanilla's chance: sound health, a good pace. */
    static final double HEALTH = 30;
    static final double SPEED = 0.3;
    /** The horse finds its way as far as its rider would: farther than a horse's own 16 blocks. */
    static final double FOLLOW_RANGE = 32;
    /** A horse left behind stays within this of where it was left. */
    static final int TETHER = 4;

    private Steeds() {
    }

    /** Whether {@code entity} is the horse of one of the village's soldiers. */
    public static boolean isTroopSteed(Entity entity) {
        return entity.getTags().contains(TAG);
    }

    /** A new horse for {@code rider}, as {@code steed} says, beside it; empty if that type is not a mob. */
    static Optional<Mob> bring(ServerLevel level, Steed steed, Actor rider) {
        if (!(steed.entity().create(level, EntitySpawnReason.MOB_SUMMONED) instanceof Mob horse)) {
            return Optional.empty();
        }
        horse.snapTo(rider.getX(), rider.getY(), rider.getZ(), rider.getYRot(), 0);
        // A coat of chance, as a horse of the plains has; its numbers are a warhorse's.
        if (horse instanceof net.minecraft.world.entity.animal.equine.Horse coated) {
            var coats = net.minecraft.world.entity.animal.equine.Variant.values();
            coated.setComponent(net.minecraft.core.component.DataComponents.HORSE_VARIANT,
                    coats[level.getRandom().nextInt(coats.length)]);
        }
        setBase(horse, Attributes.MAX_HEALTH, HEALTH);
        setBase(horse, Attributes.MOVEMENT_SPEED, SPEED);
        setBase(horse, Attributes.FOLLOW_RANGE, FOLLOW_RANGE);
        horse.setHealth(horse.getMaxHealth());
        if (horse instanceof AbstractHorse tamed) {
            tamed.setTamed(true);
            tamed.setOwner(rider);
        }
        horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        horse.setDropChance(EquipmentSlot.SADDLE, 0);
        harness(horse, steed);
        horse.setPersistenceRequired();
        horse.addTag(TAG);
        if (horse instanceof PathfinderMob walker) {
            Actor.keepOutOfWater(walker);
        }
        level.addFreshEntity(horse);
        return Optional.of(horse);
    }

    /** Puts on the armor {@code steed} says (none: bare), if it is not on already. Never dropped. */
    static void harness(Mob horse, Steed steed) {
        var armor = steed.armor().map(ItemStack::new).orElse(ItemStack.EMPTY);
        if (!ItemStack.isSameItem(horse.getItemBySlot(EquipmentSlot.BODY), armor)
                || horse.getItemBySlot(EquipmentSlot.BODY).isEmpty() != armor.isEmpty()) {
            horse.setItemSlot(EquipmentSlot.BODY, armor);
        }
        horse.setDropChance(EquipmentSlot.BODY, 0);
    }

    /** Left where it stands: it keeps within {@link #TETHER} of the spot, and stops. */
    static void tie(Mob horse) {
        horse.getNavigation().stop();
        horse.setHomeTo(horse.blockPosition(), TETHER);
    }

    /** Ridden again: free of its tether. */
    static void untie(Mob horse) {
        horse.clearHome();
    }

    /** Back to the stables: it leaves the world in a puff, as a despawned animal. */
    static void sendBack(Mob horse) {
        if (horse.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.POOF, horse.getX(), horse.getY() + horse.getBbHeight() / 2, horse.getZ(),
                    12, horse.getBbWidth() / 2, horse.getBbHeight() / 2, horse.getBbWidth() / 2, 0.02);
        }
        horse.ejectPassengers();
        horse.discard();
    }

    /**
     * Loader hook ({@code onEntityLoad}): a troop horse sent back while it was not loaded
     * ({@link SteedsSavedData}) goes now.
     */
    public static void entered(Entity entity) {
        if (entity instanceof Mob horse && isTroopSteed(entity) && entity.level() instanceof ServerLevel level
                && level.getDataStorage().computeIfAbsent(SteedsSavedData.TYPE).takeBack(entity.getUUID())) {
            sendBack(horse);
        }
    }

    /**
     * Loader hook (a player uses an entity): nobody but its soldier rides a troop horse, nor leads,
     * feeds, names or opens it. Refused with a word on the action bar.
     */
    public static InteractionResult onEntityUse(Player player, Entity target) {
        if (!isTroopSteed(target)) {
            return InteractionResult.PASS;
        }
        if (!player.level().isClientSide()) {
            player.displayClientMessage(Component.translatable("citymustgrow.steed.not_yours"), true);
        }
        return InteractionResult.FAIL;
    }

    /** Where the horse is, for the soldier's book. */
    static BlockPos at(Mob horse) {
        return horse.blockPosition();
    }

    private static void setBase(Mob mob, Holder<Attribute> attribute, double value) {
        var instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }
}
