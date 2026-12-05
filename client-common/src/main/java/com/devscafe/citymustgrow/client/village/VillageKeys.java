package com.devscafe.citymustgrow.client.village;

import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * The mod's keys, in Miscellaneous: open the book of the village you stand in (V by default), show
 * or hide where the village builds (N by default).
 */
public final class VillageKeys {

    public static final KeyMapping OPEN_BOOK = new KeyMapping("key.citymustgrow.village_book", GLFW.GLFW_KEY_V,
            KeyMapping.Category.MISC);
    public static final KeyMapping BUILD_ZONES = new KeyMapping("key.citymustgrow.build_zones", GLFW.GLFW_KEY_N,
            KeyMapping.Category.MISC);

    private VillageKeys() {
    }
}
