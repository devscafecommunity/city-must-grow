package com.devscafe.citymustgrow.client.map;

import java.util.Optional;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The minimap in the top-right corner while the player carries a kingdom's map: the land around
 * them (north up, or turned with them), and under it where they stand and, when marching, the next
 * step of the march (Mount &amp; Blade's way: where to, how far, which way).
 */
public final class MinimapHud {

    /** The HUD layer's id on both loaders. */
    public static final Identifier ID = Identifier.fromNamespaceAndPath("citymustgrow", "minimap");

    private static final int MARGIN = 4;
    private static final int BORDER = 0xFF3A2A18;
    private static final int BORDER_LIGHT = 0xFFC8A870;
    private static final int TEXT = 0xFFE8E0D0;
    private static final int MARCH = 0xFFFF8070;

    private final KingdomMaps maps;

    public MinimapHud(KingdomMaps maps) {
        this.maps = maps;
    }

    /** Loader HUD hook. */
    public void render(GuiGraphics graphics, DeltaTracker delta) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        var settings = maps.settings();
        if (player == null || minecraft.level == null || !settings.minimap || minecraft.options.hideGui
                || minecraft.getDebugOverlay().showDebugScreen() || !KingdomMaps.carries(player)) {
            return;
        }
        float partial = delta.getGameTimeDeltaPartialTick(false);
        double x = player.xo + (player.getX() - player.xo) * partial;
        double z = player.zo + (player.getZ() - player.zo) * partial;
        float yaw = player.getViewYRot(partial);
        int size = settings.sizePixels();
        int left = graphics.guiWidth() - size - MARGIN;
        int top = MARGIN;
        graphics.fill(left - 2, top - 2, left + size + 2, top + size + 2, BORDER);
        graphics.fill(left - 1, top - 1, left + size + 1, top + size + 1, BORDER_LIGHT);
        double turn = settings.rotate ? Math.PI - Math.toRadians(yaw) : 0;
        var view = new MapView(x, z, settings.minimapScale, turn, left + size / 2.0, top + size / 2.0);
        var death = player.getLastDeathLocation()
                .filter(place -> place.dimension().equals(minecraft.level.dimension()))
                .map(place -> new int[] {place.pos().getX(), place.pos().getZ()});
        maps.painter().paint(graphics, minecraft.font, new MapPainter.Scene(view, left, top, size, size,
                ExploredTerrain.dimension(minecraft.level), x, z, yaw, death, false));
        if (settings.rotate) {
            // North, wherever it has turned to.
            var north = view.toScreen(x, z - size / 2.0 / view.scale() * 0.85);
            graphics.drawString(minecraft.font, "N", (int) north[0] - 2, (int) north[1] - 4, 0xFFFF5050, true);
        }
        if (settings.coordinates) {
            var where = player.blockPosition().getX() + ", " + player.blockPosition().getY() + ", " + player.blockPosition().getZ();
            int width = minecraft.font.width(where);
            graphics.drawString(minecraft.font, where, left + size - width, top + size + 4, TEXT, true);
        }
        march(x, z).ifPresent(text -> {
            int width = minecraft.font.width(text);
            graphics.drawString(minecraft.font, text, graphics.guiWidth() - MARGIN - width, top + size + 4
                    + (settings.coordinates ? 10 : 0), MARCH, true);
        });
    }

    /** The next step of the march, in words. */
    private Optional<Component> march(double x, double z) {
        var state = maps.state();
        return state.destination().flatMap(place -> state.step(x, z).map(step -> Component.translatable(
                "citymustgrow.map.march", place.name().isEmpty() ? Component.translatable("citymustgrow.map.destination")
                        : Component.literal(place.name()),
                (int) Math.round(step.remaining()),
                Component.translatable("citymustgrow.map.compass." + step.bearing(x, z)))));
    }
}
