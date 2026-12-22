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

    /** How many makers were told so far: what a test watches, since the telling is a line of chat. */
    private static final java.util.concurrent.atomic.AtomicInteger TOLD = new java.util.concurrent.atomic.AtomicInteger();

    public static int told() {
        return TOLD.get();
    }

    /**
     * A soldier of {@code level} was armed with {@code weapon}: its maker, if a player here, hears
     * of it. Returns whether someone was told.
     */
    public static boolean carried(ServerLevel level, WeaponRecipe weapon) {
        if (weapon.maker().isEmpty() || !Apprentices.enabled()) {
            return false;
        }
        var maker = level.getServer().getPlayerList().getPlayerByName(weapon.maker());
        if (maker == null) {
            return false;
        }
        maker.sendSystemMessage(Component.translatable("citymustgrow.apprentice.smith.spear.carried").withStyle(ChatFormatting.GOLD));
        TOLD.incrementAndGet();
        return true;
    }
}
