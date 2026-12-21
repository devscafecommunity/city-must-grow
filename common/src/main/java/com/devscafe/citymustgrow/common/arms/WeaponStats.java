package com.devscafe.citymustgrow.common.arms;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** A weapon's damage and attack speed as wielded in the main hand, read from its attribute modifiers. */
public final class WeaponStats {

    private static final double HAND_DAMAGE = 1.0;
    private static final double HAND_SPEED = 4.0;

    private WeaponStats() {
    }

    /** The damage a blow of {@code stack} deals (a bare hand's 1 and the item's own). */
    public static double damage(ItemStack stack) {
        return modifiers(stack).compute(Attributes.ATTACK_DAMAGE, HAND_DAMAGE, EquipmentSlot.MAINHAND);
    }

    /** Attacks a second with {@code stack}. */
    public static double speed(ItemStack stack) {
        return modifiers(stack).compute(Attributes.ATTACK_SPEED, HAND_SPEED, EquipmentSlot.MAINHAND);
    }

    private static ItemAttributeModifiers modifiers(ItemStack stack) {
        return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
    }
}
