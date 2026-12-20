package com.devscafe.citymustgrow.client.cartography;

import com.devscafe.citymustgrow.protocol.HandView;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The plan on the ground while the Cartographer's Hand is held (decision mao-do-cartografo): each
 * zone's border in its colour, the lots outlined by what they hold, where the village would put the
 * pinned building, the roads ordered and the pin, in dust near the player. Particles are the
 * client's own, so nothing of this reaches the world.
 */
public final class HandOutline {

    private static final int DRAW_EVERY_TICKS = 10;
    private static final int DRAW_RANGE = 48;

    /** The item's id (the item itself is registered by the server side, which the client does not see). */
    public static final Identifier ITEM = Identifier.fromNamespaceAndPath("citymustgrow", "cartographers_hand");

    private HandView view = HandView.NONE;
    private int ticks;

    public void update(HandView received) {
        view = received;
    }

    public HandView view() {
        return view;
    }

    public void tick(Minecraft minecraft) {
        if (!view.inside() || minecraft.level == null || minecraft.player == null || !holds(minecraft.player)
                || ++ticks % DRAW_EVERY_TICKS != 0) {
            return;
        }
        var player = minecraft.player.blockPosition();
        for (var zone : view.zones()) {
            if (near(zone.minX(), zone.minZ(), zone.maxX(), zone.maxZ(), player.getX(), player.getZ())) {
                border(minecraft, dust(HandPalette.zone(zone.kind()), 1.3f), zone.minX(), zone.minZ(), zone.maxX() + 1, zone.maxZ() + 1, 1);
            }
        }
        for (var lot : view.lots()) {
            if (near(lot.x(), lot.z(), lot.x() + lot.width(), lot.z() + lot.depth(), player.getX(), player.getZ())) {
                int step = lot.kind() == HandView.LotKind.BUILT ? 2 : 1;
                border(minecraft, dust(lot.ordered() ? HandPalette.DOOMED : HandPalette.lot(lot.kind()), 0.9f), lot.x(), lot.z(),
                        lot.x() + lot.width(), lot.z() + lot.depth(), step);
            }
        }
        for (var road : view.roads()) {
            line(minecraft, dust(HandPalette.ROAD, 1.0f), road.fromX(), road.fromZ(), road.toX(), road.toZ());
        }
        var pin = view.pin();
        if (pin.pinned() && pin.spot()) {
            for (int up = 0; up < 6; up++) {
                dot(minecraft, dust(HandPalette.PIN, 1.5f), pin.x() + 0.5, ground(minecraft, pin.x(), pin.z()) + 0.5 + up * 0.5, pin.z() + 0.5);
            }
        }
    }

    /** Whether {@code player} holds the Hand in either hand. */
    public static boolean holds(Player player) {
        return is(player.getMainHandItem()) || is(player.getOffhandItem());
    }

    private static boolean is(ItemStack stack) {
        return !stack.isEmpty() && ITEM.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static boolean near(int minX, int minZ, int maxX, int maxZ, int x, int z) {
        return x > minX - DRAW_RANGE && x < maxX + DRAW_RANGE && z > minZ - DRAW_RANGE && z < maxZ + DRAW_RANGE;
    }

    private static DustParticleOptions dust(int rgb, float size) {
        return new DustParticleOptions(rgb, size);
    }

    /** The border of the box from ({@code x0}, {@code z0}) to ({@code x1}, {@code z1}) (block edges), on the ground. */
    private static void border(Minecraft minecraft, DustParticleOptions dust, int x0, int z0, int x1, int z1, int step) {
        for (int x = x0; x <= x1; x += step) {
            dot(minecraft, dust, x, ground(minecraft, Math.min(x, x1 - 1), z0) + 0.2, z0);
            dot(minecraft, dust, x, ground(minecraft, Math.min(x, x1 - 1), z1 - 1) + 0.2, z1);
        }
        for (int z = z0; z <= z1; z += step) {
            dot(minecraft, dust, x0, ground(minecraft, x0, Math.min(z, z1 - 1)) + 0.2, z);
            dot(minecraft, dust, x1, ground(minecraft, x1 - 1, Math.min(z, z1 - 1)) + 0.2, z);
        }
    }

    private static void line(Minecraft minecraft, DustParticleOptions dust, int x0, int z0, int x1, int z1) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
        for (int i = 0; i <= steps; i += 2) {
            double t = steps == 0 ? 0 : (double) i / steps;
            int x = (int) Math.round(x0 + (x1 - x0) * t);
            int z = (int) Math.round(z0 + (z1 - z0) * t);
            dot(minecraft, dust, x + 0.5, ground(minecraft, x, z) + 0.2, z + 0.5);
        }
    }

    private static int ground(Minecraft minecraft, int x, int z) {
        return minecraft.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /**
     * One mote of dust, shown whatever the particle setting and however far the camera (the governor
     * holding the Hand asked to see the plan), but only within {@link #DRAW_RANGE} of the player, so a
     * large village never floods the particle engine.
     */
    private static void dot(Minecraft minecraft, DustParticleOptions dust, double x, double y, double z) {
        double dx = x - minecraft.player.getX();
        double dz = z - minecraft.player.getZ();
        if (dx * dx + dz * dz <= (double) DRAW_RANGE * DRAW_RANGE) {
            minecraft.level.addAlwaysVisibleParticle(dust, true, x, y, z, 0, 0, 0);
        }
    }
}
