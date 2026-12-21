package com.devscafe.citymustgrow.client.formation;

import com.devscafe.citymustgrow.protocol.FormationCommand;
import java.util.Locale;

/** The lang keys of the formations' menu and HUD: one per group, page and order. */
public final class FormationWords {

    static final String PREFIX = "citymustgrow.formation.";

    private FormationWords() {
    }

    public static String group(FormationCommand.Group group) {
        return PREFIX + "group." + lower(group);
    }

    public static String category(FormationCommand.Category category) {
        return PREFIX + "category." + lower(category);
    }

    public static String order(FormationCommand.Order order) {
        return PREFIX + "order." + lower(order);
    }

    /** The short word of a standing order on the HUD's line. */
    public static String standing(FormationCommand.Order order) {
        return PREFIX + "standing." + lower(order);
    }

    private static String lower(Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT);
    }
}
