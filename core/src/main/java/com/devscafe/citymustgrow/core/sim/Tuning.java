package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.village.Boom;
import com.devscafe.citymustgrow.core.village.Decline;
import java.util.function.Supplier;

/**
 * How the server tunes the village's daily life (its config), read each simulated day so a reload
 * applies at once: how villages decline and how young ones boom.
 */
public record Tuning(Supplier<Decline> decline, Supplier<Boom> boom) {

    /** As the mod ships it. */
    public static final Tuning DEFAULT = new Tuning(() -> Decline.DEFAULT, () -> Boom.DEFAULT);
}
