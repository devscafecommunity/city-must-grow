package com.devscafe.citymustgrow.client.village;

import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** The mod's key: open the book of the village you stand in (V by default, in Miscellaneous). */
public final class VillageKeys {

    public static final KeyMapping OPEN_BOOK = new KeyMapping("key.citymustgrow.village_book", GLFW.GLFW_KEY_V,
            KeyMapping.Category.MISC);

    private VillageKeys() {
    }
}
