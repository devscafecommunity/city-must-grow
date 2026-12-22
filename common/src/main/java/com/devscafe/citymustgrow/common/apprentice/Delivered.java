package com.devscafe.citymustgrow.common.apprentice;

import com.devscafe.citymustgrow.core.weapon.WeaponRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * The weapons players left at a village's armoury. A weapon carries its maker's name
 * ({@link WeaponRecipe#maker}), so nothing is kept here: when the armoury arms a soldier with one,
 * its maker, if in the world, is told.
 */
public final class Delivered {

    private Delivered() {
    }

    /** A soldier of {@code level} was armed with {@code weapon}: its maker, if a player here, hears of it. */
    public static void carried(ServerLevel level, WeaponRecipe weapon) {
        if (weapon.maker().isEmpty() || !Apprentices.enabled()) {
            return;
        }
        var maker = level.getServer().getPlayerList().getPlayerByName(weapon.maker());
        if (maker != null) {
            maker.sendSystemMessage(Component.translatable("citymustgrow.apprentice.smith.spear.carried").withStyle(ChatFormatting.GOLD));
        }
    }
}
