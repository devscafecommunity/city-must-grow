package com.devscafe.citymustgrow.client.village;

import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * The mod's keys, in Miscellaneous: a summary of the village you stand in (V by default; its book is
 * read at its board), show or hide where the village builds (N by default).
 */
public final class VillageKeys {

    public static final KeyMapping SUMMARY = new KeyMapping("key.citymustgrow.village_summary", GLFW.GLFW_KEY_V,
            KeyMapping.Category.MISC);
    public static final KeyMapping BUILD_ZONES = new KeyMapping("key.citymustgrow.build_zones", GLFW.GLFW_KEY_N,
            KeyMapping.Category.MISC);
    /** Opens the journal of missions (decision missoes §6). */
    public static final KeyMapping JOURNAL = new KeyMapping("key.citymustgrow.journal", GLFW.GLFW_KEY_J,
            KeyMapping.Category.MISC);

    private VillageKeys() {
    }
}
