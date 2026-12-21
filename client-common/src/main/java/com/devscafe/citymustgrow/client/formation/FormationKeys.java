package com.devscafe.citymustgrow.client.formation;

import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** The formations' key (decision formacoes §4): opens the orders' menu, goes back a page, closes it. G by default. */
public final class FormationKeys {

    public static final KeyMapping MENU = new KeyMapping("key.citymustgrow.formations", GLFW.GLFW_KEY_G, KeyMapping.Category.MISC);

    private FormationKeys() {
    }
}
