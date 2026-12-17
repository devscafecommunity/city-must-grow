package com.devscafe.citymustgrow.client.village;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;

/**
 * Points a person out in the world, from the census: a column of sparks over their head for a few
 * seconds. Only the client sees it; the person is not told anything.
 */
public final class Highlight {

    /** How long a person stays pointed out. */
    static final int TICKS = 200;
    private static final int EVERY = 3;

    private int entity = -1;
    private int left;

    /** Points out the entity {@code id} (replacing whoever was pointed out). */
    public void show(int id) {
        entity = id;
        left = TICKS;
    }

    /** The entity pointed out now, or -1. */
    public int showing() {
        return left > 0 ? entity : -1;
    }

    public void tick(Minecraft minecraft) {
        if (left <= 0) {
            return;
        }
        left--;
        var level = minecraft.level;
        var target = level == null ? null : level.getEntity(entity);
        if (target == null) {
            return;
        }
        if (left % EVERY == 0) {
            double top = target.getY() + target.getBbHeight() + 0.4;
            level.addParticle(ParticleTypes.END_ROD, target.getX(), top, target.getZ(), 0, 0.05, 0);
            level.addParticle(ParticleTypes.HAPPY_VILLAGER, target.getX(), top + 0.6, target.getZ(), 0, 0, 0);
        }
    }
}
