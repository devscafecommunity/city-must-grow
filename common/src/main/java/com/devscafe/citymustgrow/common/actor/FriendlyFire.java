package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.core.defense.Allegiance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;

/**
 * Friendly fire, held back (playtest 2026-12-20: mercenaries hit by their comrades' stray arrows
 * turned on each other): whose side an entity of the world is on ({@link Allegiance}), and whether a
 * blow is held back. The rule is the core's; this only reads the entities.
 *
 * <p>An actor says its own side ({@link Actor#allegiance}); a player is a player; a villager and an
 * iron golem (a village's own guardian) stand with the people; anything else is on no side.
 */
public final class FriendlyFire {

    private FriendlyFire() {
    }

    /** Whose side {@code entity} is on. */
    public static Allegiance of(Entity entity) {
        return switch (entity) {
            case Actor actor -> actor.allegiance();
            case Player player -> Allegiance.player(player.getUUID());
            case AbstractVillager villager -> Allegiance.PEOPLE;
            case IronGolem golem -> Allegiance.PEOPLE;
            default -> Allegiance.NONE;
        };
    }

    /**
     * Whether the blow {@code source} to {@code victim} is held back: it comes (by hand or by an
     * arrow, whose owner counts) from one of the realm's arms and the victim is on their side.
     */
    public static boolean spared(LivingEntity victim, DamageSource source) {
        var by = source.getEntity();
        return by != null && by != victim && of(by).spares(of(victim));
    }

    /** Whether {@code one} and {@code other} are on one side: neither takes the other as a target. */
    public static boolean allies(Entity one, Entity other) {
        return of(one).allies(of(other));
    }
}
