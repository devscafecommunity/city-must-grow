package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.client.quest.QuestWords;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.Optional;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The minimap in the top-right corner while the player carries a kingdom's map: the land around
 * them (north up, or turned with them), and under it where they stand and, when marching, the next
 * step of the march (Mount &amp; Blade's way: where to, how far, which way); the mission followed,
 * an arrow on the rim while its place is beyond the minimap and a line with how far and which way.
 */
public final class MinimapHud {

    /** The HUD layer's id on both loaders. */
    public static final Identifier ID = Identifier.fromNamespaceAndPath("citymustgrow", "minimap");

    private static final int MARGIN = 4;
    private static final int BORDER = 0xFF3A2A18;
    private static final int BORDER_LIGHT = 0xFFC8A870;
    private static final int TEXT = 0xFFE8E0D0;
    private static final int MARCH = 0xFFFF8070;
    private static final int QUEST_TEXT = 0xFFE8C860;
    /** How far in from the rim the arrow to the mission followed stands. */
    private static final int EDGE_INSET = 5;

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
        int line = top + size + 4 + (settings.coordinates ? 10 : 0);
        var march = march(x, z);
        march.ifPresent(text -> {
            int width = minecraft.font.width(text);
            graphics.drawString(minecraft.font, text, graphics.guiWidth() - MARGIN - width, line, MARCH, true);
        });
        int questLine = line + (march.isPresent() ? 10 : 0);
        if (settings.shows(MapLayer.QUESTS)) {
            maps.state().tracked().ifPresent(pin -> tracked(graphics, minecraft, view, left, top, size, pin, x, z, questLine));
        }
    }

    /**
     * The mission followed: an arrow on the rim towards its most pressing place while that is beyond
     * the minimap, and under it a line with its title, how far and which way.
     */
    private static void tracked(GuiGraphics graphics, Minecraft minecraft, MapView view, int left, int top, int size,
                                KingdomMap.QuestPin pin, double x, double z, int line) {
        var goal = pin.goal();
        var kind = MarkerKinds.quest(pin.source());
        int colour = 0xFF000000 | kind.colour();
        var at = view.toScreen(goal.x() + 0.5, goal.z() + 0.5);
        EdgeArrow.towards(at[0], at[1], left, top, size, size, EDGE_INSET).ifPresent(arrow -> arrow(graphics, arrow, colour));
        var step = new RoutePlanner.Step(new RoutePlanner.Point(goal.x(), goal.z()), 0, 0, false);
        int distance = (int) Math.round(Math.hypot(goal.x() + 0.5 - x, goal.z() + 0.5 - z));
        var text = Component.translatable("citymustgrow.map.tracked", QuestWords.of(pin.title()), distance,
                Component.translatable("citymustgrow.map.compass." + step.bearing(x, z)));
        int width = minecraft.font.width(text);
        graphics.drawString(minecraft.font, text, graphics.guiWidth() - MARGIN - width, line, QUEST_TEXT, true);
    }

    /** A wedge on the rim pointing the way, outlined. */
    private static void arrow(GuiGraphics graphics, EdgeArrow.Arrow arrow, int colour) {
        double dx = Math.cos(arrow.angle());
        double dy = Math.sin(arrow.angle());
        for (int pass = 0; pass < 2; pass++) {
            int fill = pass == 0 ? 0xFF000000 : colour;
            double grow = pass == 0 ? 1 : 0;
            for (double t = -3 - grow; t <= 3 + grow; t += 0.5) {
                double half = (3 + grow - t) * 0.6;
                for (double s = -half; s <= half; s += 0.5) {
                    int px = (int) Math.floor(arrow.x() + dx * t - dy * s);
                    int py = (int) Math.floor(arrow.y() + dy * t + dx * s);
                    graphics.fill(px, py, px + 1, py + 1, fill);
                }
            }
        }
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
