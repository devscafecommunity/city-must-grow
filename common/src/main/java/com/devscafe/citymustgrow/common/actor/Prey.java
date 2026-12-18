package com.devscafe.citymustgrow.common.actor;

import java.util.Comparator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.raid.Raider;

/**
 * Monsters hunt the people as they hunted villagers: a zombie or a raider with no target that sees
 * one of the people near it goes for them. Vanilla's zombies and illagers look for villagers only
 * ({@code AbstractVillager}); our people are not, so this gives them their target, once a second,
 * without touching the monsters' goals.
 */
public final class Prey {

    /** How far a monster sees one of the people (a zombie's villager hunt reaches about as far). */
    static final double SIGHT = 16;
    private static final int EVERY_TICKS = 20;

    private Prey() {
    }

    public static void step(ServerLevel level) {
        if (level.getGameTime() % EVERY_TICKS != 0) {
            return;
        }
        for (var entity : level.getAllEntities()) {
            if (entity instanceof Mob hunter && hunter.isAlive() && hunter.getTarget() == null && hunts(hunter)) {
                level.getEntitiesOfClass(Actor.class, hunter.getBoundingBox().inflate(SIGHT),
                                actor -> actor.townsfolk() && actor.isAlive() && hunter.getSensing().hasLineOfSight(actor))
                        .stream()
                        .min(Comparator.comparingDouble(hunter::distanceToSqr))
                        .ifPresent(hunter::setTarget);
            }
        }
    }

    private static boolean hunts(Mob mob) {
        return mob instanceof Zombie || mob instanceof Raider;
    }
}
