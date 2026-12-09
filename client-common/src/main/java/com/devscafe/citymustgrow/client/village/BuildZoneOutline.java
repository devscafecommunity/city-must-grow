package com.devscafe.citymustgrow.client.village;

import com.devscafe.citymustgrow.protocol.BuildZones;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The build zones of the village the player stands in, outlined with dust while the player has
 * them on ({@link VillageKeys#BUILD_ZONES}): the edge of the land the village may build on, the
 * lot being built (orange), land set aside (yellow) and finished buildings (faint grey). Particles
 * are client-side only and only near the player.
 */
public final class BuildZoneOutline {

    /** Outlines are drawn again this often (particles live about a second). */
    private static final int DRAW_EVERY_TICKS = 10;
    /** Lots and edge columns farther than this from the player are not drawn. */
    private static final int DRAW_RANGE = 64;
    private static final DustParticleOptions EDGE = new DustParticleOptions(0x40C040, 1.2f);
    private static final DustParticleOptions UNDERWAY = new DustParticleOptions(0xFF8020, 1.0f);
    private static final DustParticleOptions PLOT = new DustParticleOptions(0xFFE040, 1.0f);
    private static final DustParticleOptions BUILT = new DustParticleOptions(0xB0B0B0, 0.6f);

    private boolean on;
    private BuildZones zones = BuildZones.NONE;
    private int ticks;

    public boolean on() {
        return on;
    }

    /** Switches the outline; returns whether it is now on. */
    public boolean toggle() {
        on = !on;
        if (!on) {
            zones = BuildZones.NONE;
        }
        return on;
    }

    public void off() {
        on = false;
        zones = BuildZones.NONE;
    }

    public void update(BuildZones received) {
        zones = on ? received : BuildZones.NONE;
    }

    public BuildZones zones() {
        return zones;
    }

    /** Client tick: spawns the outline's particles every {@link #DRAW_EVERY_TICKS} ticks. */
    public void tick(Minecraft minecraft) {
        if (!on || !zones.inside() || minecraft.level == null || minecraft.player == null
                || ++ticks % DRAW_EVERY_TICKS != 0) {
            return;
        }
        var player = minecraft.player.blockPosition();
        zones.zones().stream()
                .filter(zone -> Math.abs(zone.x() - player.getX()) < DRAW_RANGE && Math.abs(zone.z() - player.getZ()) < DRAW_RANGE)
                .forEach(zone -> outlineLot(minecraft, zone));
        outlineEdge(minecraft);
    }

    private void outlineLot(Minecraft minecraft, BuildZones.Zone zone) {
        var dust = switch (zone.kind()) {
            case UNDERWAY -> UNDERWAY;
            case PLOT -> PLOT;
            case BUILT -> BUILT;
        };
        int step = zone.kind() == BuildZones.Kind.BUILT ? 2 : 1;
        double y = zone.y() + 1.2;
        for (int dx = 0; dx <= zone.width(); dx += step) {
            dot(minecraft, dust, zone.x() + dx, y, zone.z());
            dot(minecraft, dust, zone.x() + dx, y, zone.z() + zone.depth());
        }
        for (int dz = 0; dz <= zone.depth(); dz += step) {
            dot(minecraft, dust, zone.x(), y, zone.z() + dz);
            dot(minecraft, dust, zone.x() + zone.width(), y, zone.z() + dz);
        }
    }

    /**
     * The edge of the land the village builds on (it follows the village's shape), on the ground:
     * a dot every other column, near the player only.
     */
    private void outlineEdge(Minecraft minecraft) {
        var player = minecraft.player.blockPosition();
        for (var column : zones.edge()) {
            if (((column.x() + column.z()) & 1) != 0 || Math.abs(column.x() - player.getX()) >= DRAW_RANGE
                    || Math.abs(column.z() - player.getZ()) >= DRAW_RANGE) {
                continue;
            }
            int ground = minecraft.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.x(), column.z());
            dot(minecraft, EDGE, column.x() + 0.5, ground + 0.3, column.z() + 0.5);
        }
    }

    private static void dot(Minecraft minecraft, DustParticleOptions dust, double x, double y, double z) {
        minecraft.level.addParticle(dust, x, y, z, 0, 0, 0);
    }
}
