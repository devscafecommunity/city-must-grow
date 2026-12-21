package com.devscafe.citymustgrow.common.commerce;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.cavalry.Steeds;
import com.devscafe.citymustgrow.core.commerce.HorseDealing;
import com.devscafe.citymustgrow.core.commerce.HorseGrade;
import com.devscafe.citymustgrow.core.commerce.HorseStats;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Variant;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.Vec3;

/**
 * What a horse deed holds and does (decision comercios §2): a horse's grade, numbers and coat in the
 * deed's custom data, read back as a {@link Deed}; a written deed brings its horse
 * ({@link #release}); a blank one, used on one's own horse within {@link #DEALER_REACH} blocks of a
 * horse dealer, takes the horse in ({@link #onEntityUse}).
 */
public final class HorseDeeds {

    /** A horse is signed over only this near a horse dealer: a deed is no stable in a pocket. */
    public static final double DEALER_REACH = 16;
    /** The horse comes this far in front of whoever reads its deed. */
    private static final double RELEASE_AHEAD = 2;
    private static final String TAG = "citymustgrow_horse";
    private static final double HALF_HEART = 2;

    /** A horse on paper. */
    public record Deed(HorseGrade grade, HorseStats stats, int coat) {

        public Deed {
            Objects.requireNonNull(grade, "grade");
            Objects.requireNonNull(stats, "stats");
        }
    }

    private HorseDeeds() {
    }

    /** A deed with nothing on it yet. */
    public static ItemStack blank() {
        return new ItemStack(HorseDeedItem.get());
    }

    /** A deed of {@code deed}'s horse: its numbers in its lore, read before it is bought. */
    public static ItemStack written(Deed deed) {
        var stack = new ItemStack(HorseDeedItem.get());
        var horse = new CompoundTag();
        horse.putString("grade", deed.grade().key());
        horse.putDouble("speed", deed.stats().speed());
        horse.putDouble("jump", deed.stats().jump());
        horse.putDouble("health", deed.stats().health());
        horse.putInt("coat", deed.coat());
        var data = new CompoundTag();
        data.put(TAG, horse);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        stack.set(DataComponents.ITEM_NAME, Component.translatable("item.citymustgrow.horse_deed.of",
                Component.translatable(gradeKey(deed.grade()))));
        stack.set(DataComponents.LORE, lore(deed));
        return stack;
    }

    /** The lines a deed shows: coat, speed, jump and health as a rider reads them. */
    static ItemLore lore(Deed deed) {
        var stats = deed.stats();
        return new ItemLore(List.of(
                line(Component.translatable("citymustgrow.horse.coat", Component.translatable(coatKey(deed.coat())))),
                line(Component.translatable("citymustgrow.horse.speed", String.format(Locale.ROOT, "%.1f", stats.blocksPerSecond()))),
                line(Component.translatable("citymustgrow.horse.jump", String.format(Locale.ROOT, "%.1f", stats.jumpBlocks()))),
                line(Component.translatable("citymustgrow.horse.health", String.format(Locale.ROOT, "%.1f", stats.health() / HALF_HEART)))));
    }

    private static Component line(net.minecraft.network.chat.MutableComponent text) {
        return text.withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY));
    }

    public static String gradeKey(HorseGrade grade) {
        return "citymustgrow.horse.grade." + grade.key();
    }

    static String coatKey(int coat) {
        return "citymustgrow.horse.coat." + Variant.byId(coat).getSerializedName();
    }

    /** The horse a deed holds; empty for a blank one, or anything else. */
    public static Optional<Deed> read(ItemStack stack) {
        if (!stack.is(HorseDeedItem.get())) {
            return Optional.empty();
        }
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(TAG).map(horse ->
                new Deed(HorseGrade.of(horse.getStringOr("grade", "")), new HorseStats(
                        positive(horse.getDoubleOr("speed", 0)), positive(horse.getDoubleOr("jump", 0)),
                        positive(horse.getDoubleOr("health", 0))), horse.getIntOr("coat", 0)));
    }

    /** A number read back from a deed a player could have edited: never zero or less. */
    private static double positive(double value) {
        return value > 0 ? value : HorseGrade.NAG.speed().low();
    }

    /**
     * Brings the horse of the deed in {@code hand}: in front of {@code owner}, tamed, saddled, theirs;
     * the deed is used up. A blank deed only says how it is filled.
     */
    public static InteractionResult release(ServerPlayer owner, InteractionHand hand) {
        var stack = owner.getItemInHand(hand);
        var deed = read(stack);
        if (deed.isEmpty()) {
            owner.displayClientMessage(Component.translatable("citymustgrow.horse.deed.blank"), true);
            return InteractionResult.CONSUME;
        }
        var level = owner.level();
        var look = owner.getLookAngle();
        var ahead = new Vec3(look.x, 0, look.z);
        var at = owner.position().add(ahead.lengthSqr() < 1.0E-4 ? Vec3.ZERO : ahead.normalize().scale(RELEASE_AHEAD));
        var horse = bring(level, deed.get(), owner, at);
        if (horse.isEmpty()) {
            return InteractionResult.FAIL;
        }
        stack.consume(1, owner);
        owner.displayClientMessage(Component.translatable("citymustgrow.horse.deed.released",
                Component.translatable(gradeKey(deed.get().grade()))).withStyle(ChatFormatting.GREEN), true);
        return InteractionResult.SUCCESS_SERVER;
    }

    /** A horse of the deed at {@code at}, tamed by and saddled for {@code owner}. */
    public static Optional<Horse> bring(ServerLevel level, Deed deed, Player owner, Vec3 at) {
        var horse = EntityType.HORSE.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (horse == null) {
            return Optional.empty();
        }
        horse.snapTo(at.x, at.y, at.z, owner.getYRot(), 0);
        horse.setComponent(DataComponents.HORSE_VARIANT, Variant.byId(deed.coat()));
        setBase(horse, Attributes.MOVEMENT_SPEED, deed.stats().speed());
        setBase(horse, Attributes.JUMP_STRENGTH, deed.stats().jump());
        setBase(horse, Attributes.MAX_HEALTH, deed.stats().health());
        horse.setHealth(horse.getMaxHealth());
        horse.setTamed(true);
        horse.setOwner(owner);
        horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        horse.setPersistenceRequired();
        level.addFreshEntity(horse);
        return Optional.of(horse);
    }

    /** The deed of a living horse: its grade read from its numbers. */
    public static Deed of(Horse horse) {
        var stats = new HorseStats(base(horse, Attributes.MOVEMENT_SPEED), base(horse, Attributes.JUMP_STRENGTH),
                base(horse, Attributes.MAX_HEALTH));
        return new Deed(HorseDealing.gradeOf(stats), stats, horse.getVariant().getId());
    }

    /**
     * Loader hook (a player uses an entity): a blank deed in the main hand on one's own horse, before
     * a horse dealer, takes the horse in; its saddle and armour go back to the player. Away from a
     * dealer the player is told so. Anything else: {@code PASS}.
     */
    public static InteractionResult onEntityUse(Player player, InteractionHand hand, Entity target) {
        var stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !stack.is(HorseDeedItem.get()) || read(stack).isPresent()
                || !(target instanceof Horse horse) || !horse.isTamed() || Steeds.isTroopSteed(horse)
                || !player.equals(horse.getOwner())) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer owner) || !(player.level() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        if (!Commerce.on(level)) {
            return InteractionResult.PASS;
        }
        if (level.getEntitiesOfClass(Actor.class, horse.getBoundingBox().inflate(DEALER_REACH), HorseDealers::isDealer).isEmpty()) {
            owner.displayClientMessage(Component.translatable("citymustgrow.horse.deed.no_dealer"), true);
            return InteractionResult.FAIL;
        }
        var deed = of(horse);
        for (var slot : List.of(EquipmentSlot.SADDLE, EquipmentSlot.BODY)) {
            var gear = horse.getItemBySlot(slot);
            if (!gear.isEmpty()) {
                owner.getInventory().placeItemBackInInventory(gear.copy());
                horse.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
        horse.ejectPassengers();
        horse.discard();
        stack.shrink(1);
        owner.getInventory().placeItemBackInInventory(written(deed));
        owner.displayClientMessage(Component.translatable("citymustgrow.horse.deed.signed",
                Component.translatable(gradeKey(deed.grade()))).withStyle(ChatFormatting.GREEN), true);
        return InteractionResult.SUCCESS_SERVER;
    }

    private static double base(Horse horse, Holder<Attribute> attribute) {
        var instance = horse.getAttribute(attribute);
        return instance == null ? attribute.value().getDefaultValue() : instance.getBaseValue();
    }

    private static void setBase(Horse horse, Holder<Attribute> attribute, double value) {
        var instance = horse.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }
}
