package com.devscafe.citymustgrow.common.actor;

import net.minecraft.world.entity.Entity;

/**
 * Outlaws (decision bandidos-e-desvantagem §1): those who carry {@link #OUTLAW} are everyone's foes,
 * as monsters are. Combatants (guards, a retinue) pick fights with them, the people keep away from
 * them, and a village's defence counts them as threats. Outlaws never pick fights with each other.
 */
public final class Foes {

    /** Every outlaw's body carries this tag (bandits now; any outlaw later). */
    public static final String OUTLAW = "citymustgrow.outlaw";

    private Foes() {
    }

    /** Whether {@code entity} is an outlaw. */
    public static boolean outlaw(Entity entity) {
        return entity.getTags().contains(OUTLAW);
    }

    /** Whether {@code fighter} takes {@code target} for a foe it should fight: an outlaw, unless it is one itself. */
    public static boolean foe(Entity fighter, Entity target) {
        return outlaw(target) && !outlaw(fighter);
    }
}
