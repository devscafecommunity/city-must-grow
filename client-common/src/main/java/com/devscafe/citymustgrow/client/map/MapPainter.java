package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * Draws the kingdom's map into a box of the screen, for the minimap and for the map in hand alike:
 * the land explored, then the kingdoms' lands, the roads, the caravans on their routes, the march
 * the player set, their marks, bed and last death, the villages and the players, and the player
 * last of all. Lines and marks are drawn in screen space (so they stay crisp whatever the zoom), the
 * land as textures turned and scaled with the view.
 */
public final class MapPainter {

    public static final int UNEXPLORED = 0xFF202024;
    private static final int ROAD = 0xFFB08850;
    private static final int ROAD_EDGE = 0xFF5A4028;
    private static final int TRADE = 0xFFE0A030;
    private static final int CARAVAN = 0xFFFFE080;
    private static final int ROUTE = 0xFFFF3030;
    private static final int VILLAGE = 0xFFF0F0F0;
    private static final int CAPITAL = 0xFFFFD040;
    private static final int HOME = 0xFF60E060;
    private static final int PLAYER = 0xFF60C0FF;
    private static final int SELF = 0xFFFFFFFF;
    private static final int BED = 0xFFD03030;
    private static final int DEATH = 0xFFB0B0B0;
    private static final int OUTLINE = 0xFF000000;
    private static final int LAND_LINE = 0xC0FFFFFF;

    /** What to draw. */
    public record Scene(MapView view, int left, int top, int width, int height, String dimension, double selfX, double selfZ,
                        float selfYaw, Optional<int[]> death, boolean labels) {
    }

    private final MapSettings settings;
    private final ExploredTerrain terrain;
    private final KingdomMapState state;
    private final Waypoints waypoints;

    public MapPainter(MapSettings settings, ExploredTerrain terrain, KingdomMapState state, Waypoints waypoints) {
        this.settings = settings;
        this.terrain = terrain;
        this.state = state;
        this.waypoints = waypoints;
    }

    public void paint(GuiGraphics graphics, Font font, Scene scene) {
        int right = scene.left() + scene.width();
        int bottom = scene.top() + scene.height();
        graphics.enableScissor(scene.left(), scene.top(), right, bottom);
        graphics.fill(scene.left(), scene.top(), right, bottom, UNEXPLORED);
        var map = state.map();
        var view = scene.view();
        if (settings.terrain) {
            terrain(graphics, scene);
        }
        if (settings.realms || settings.villages) {
            lands(graphics, scene, map);
        }
        if (settings.roads) {
            for (var road : map.roads()) {
                polyline(graphics, scene, road.points(), ROAD_EDGE, 3, 0);
                polyline(graphics, scene, road.points(), ROAD, 1, 0);
            }
        }
        if (settings.trade) {
            for (var trade : map.trade()) {
                polyline(graphics, scene, trade.way().points(), TRADE, 1, 4);
                along(trade.way().points(), trade.progress()).ifPresent(at -> {
                    var p = view.toScreen(at[0], at[1]);
                    dot(graphics, p[0], p[1], 2, OUTLINE);
                    dot(graphics, p[0], p[1], 1, CARAVAN);
                });
            }
        }
        if (settings.route) {
            state.route().ifPresent(route -> {
                var points = route.points().stream().map(point -> new KingdomMap.Point(point.x(), point.z())).toList();
                polyline(graphics, scene, points, ROUTE, 2, 3);
                var end = view.toScreen(route.destination().x(), route.destination().z());
                flag(graphics, end[0], end[1]);
            });
        }
        if (settings.waypoints) {
            for (var mark : waypoints.in(scene.dimension())) {
                var p = view.toScreen(mark.x() + 0.5, mark.z() + 0.5);
                diamond(graphics, p[0], p[1], 3, 0xFF000000 | mark.color());
                if (scene.labels()) {
                    label(graphics, font, mark.name(), p[0], p[1] + 5, 0xFF000000 | mark.color());
                }
            }
        }
        if (settings.bedAndDeath) {
            map.bed().ifPresent(bed -> {
                var p = view.toScreen(bed.x() + 0.5, bed.z() + 0.5);
                box(graphics, p[0] - 3, p[1] - 2, 6, 4, OUTLINE);
                box(graphics, p[0] - 2, p[1] - 1, 4, 2, BED);
                box(graphics, p[0] - 2, p[1] - 1, 1, 2, 0xFFFFFFFF);
            });
            scene.death().ifPresent(death -> {
                var p = view.toScreen(death[0] + 0.5, death[1] + 0.5);
                line(graphics, scene, p[0] - 3, p[1] - 3, p[0] + 3, p[1] + 3, DEATH, 1, 0);
                line(graphics, scene, p[0] - 3, p[1] + 3, p[0] + 3, p[1] - 3, DEATH, 1, 0);
            });
        }
        if (settings.villages) {
            for (var place : map.places()) {
                var p = view.toScreen(place.x() + 0.5, place.z() + 0.5);
                boolean home = place.name().equals(map.home());
                int colour = home ? HOME : place.capital() ? CAPITAL : VILLAGE;
                int half = place.capital() ? 3 : 2;
                box(graphics, p[0] - half - 1, p[1] - half - 1, half * 2 + 2, half * 2 + 2, OUTLINE);
                box(graphics, p[0] - half, p[1] - half, half * 2, half * 2, colour);
                if (scene.labels() || place.capital() || home) {
                    label(graphics, font, place.name(), p[0], p[1] + half + 2, colour);
                }
            }
        }
        if (settings.players) {
            for (var player : map.players()) {
                var p = view.toScreen(player.x() + 0.5, player.z() + 0.5);
                dot(graphics, p[0], p[1], 2, OUTLINE);
                dot(graphics, p[0], p[1], 1, PLAYER);
                if (scene.labels()) {
                    label(graphics, font, player.name(), p[0], p[1] + 4, PLAYER);
                }
            }
        }
        self(graphics, scene);
        graphics.disableScissor();
    }

    /** The land explored: each region's texture, turned and scaled with the view. */
    private void terrain(GuiGraphics graphics, Scene scene) {
        var view = scene.view();
        double reach = view.reach(scene.width(), scene.height()) + TerrainRegion.SIDE;
        int fromX = TerrainRegion.of((int) Math.floor(view.centerX() - reach));
        int toX = TerrainRegion.of((int) Math.floor(view.centerX() + reach));
        int fromZ = TerrainRegion.of((int) Math.floor(view.centerZ() - reach));
        int toZ = TerrainRegion.of((int) Math.floor(view.centerZ() + reach));
        if ((toX - fromX + 1) * (toZ - fromZ + 1) > 400) {
            return; // farther than any land kept in memory
        }
        int[] uploads = {0};
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate((float) view.screenX(), (float) view.screenY());
        pose.rotate((float) view.turn());
        pose.scale((float) view.scale());
        for (int rx = fromX; rx <= toX; rx++) {
            for (int rz = fromZ; rz <= toZ; rz++) {
                var texture = terrain.texture(scene.dimension(), rx, rz, uploads);
                if (texture == null) {
                    continue;
                }
                pose.pushMatrix();
                pose.translate((float) (rx * TerrainRegion.SIDE - view.centerX()), (float) (rz * TerrainRegion.SIDE - view.centerZ()));
                graphics.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0F, 0F, TerrainRegion.SIDE, TerrainRegion.SIDE,
                        TerrainRegion.SIDE, TerrainRegion.SIDE);
                pose.popMatrix();
            }
        }
        pose.popMatrix();
    }

    /** The kingdoms' lands, washed in their colours, and each village's land outlined. */
    private void lands(GuiGraphics graphics, Scene scene, KingdomMap map) {
        var view = scene.view();
        for (var place : map.places()) {
            var p = view.toScreen(place.x() + 0.5, place.z() + 0.5);
            double radius = place.radius() * view.scale();
            if (settings.realms && place.realm() >= 0 && place.realm() < map.realms().size()) {
                int colour = map.realms().get(place.realm()).color();
                disc(graphics, scene, p[0], p[1], radius, 0x40000000 | colour);
                ring(graphics, scene, p[0], p[1], radius, 0xFF000000 | colour);
            } else if (settings.villages) {
                ring(graphics, scene, p[0], p[1], radius, LAND_LINE);
            }
        }
    }

    private void self(GuiGraphics graphics, Scene scene) {
        var view = scene.view();
        var at = view.toScreen(scene.selfX(), scene.selfZ());
        double yaw = Math.toRadians(scene.selfYaw());
        var ahead = view.toScreen(scene.selfX() - Math.sin(yaw), scene.selfZ() + Math.cos(yaw));
        double dx = ahead[0] - at[0];
        double dy = ahead[1] - at[1];
        double length = Math.hypot(dx, dy);
        if (length == 0) {
            return;
        }
        dx /= length;
        dy /= length;
        // An arrow: a triangle five pixels long, outlined.
        for (int pass = 0; pass < 2; pass++) {
            int colour = pass == 0 ? OUTLINE : SELF;
            double grow = pass == 0 ? 1.2 : 0;
            for (double t = -3 - grow; t <= 4 + grow; t += 0.5) {
                double half = (4 + grow - t) * 0.45;
                double cx = at[0] + dx * t;
                double cy = at[1] + dy * t;
                for (double s = -half; s <= half; s += 0.5) {
                    int x = (int) Math.floor(cx - dy * s);
                    int y = (int) Math.floor(cy + dx * s);
                    graphics.fill(x, y, x + 1, y + 1, colour);
                }
            }
        }
    }

    private void polyline(GuiGraphics graphics, Scene scene, List<KingdomMap.Point> points, int colour, int thick, int dash) {
        var view = scene.view();
        double[] previous = null;
        for (var point : points) {
            var p = view.toScreen(point.x() + 0.5, point.z() + 0.5);
            if (previous != null) {
                line(graphics, scene, previous[0], previous[1], p[0], p[1], colour, thick, dash);
            }
            previous = p;
        }
    }

    /** A line clipped to the scene, {@code thick} pixels, in dashes of {@code dash} pixels (0: solid). */
    static void line(GuiGraphics graphics, Scene scene, double x0, double y0, double x1, double y1, int colour, int thick, int dash) {
        var clipped = clip(x0, y0, x1, y1, scene.left() - 4, scene.top() - 4, scene.left() + scene.width() + 4,
                scene.top() + scene.height() + 4);
        if (clipped == null) {
            return;
        }
        double dx = clipped[2] - clipped[0];
        double dy = clipped[3] - clipped[1];
        int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
        int half = thick / 2;
        for (int i = 0; i <= steps; i++) {
            if (dash > 0 && (i / dash) % 2 == 1) {
                continue;
            }
            double t = steps == 0 ? 0 : i / (double) steps;
            int x = (int) Math.floor(clipped[0] + dx * t) - half;
            int y = (int) Math.floor(clipped[1] + dy * t) - half;
            graphics.fill(x, y, x + thick, y + thick, colour);
        }
    }

    /** Liang–Barsky: the part of a segment inside the box, or null. */
    static double[] clip(double x0, double y0, double x1, double y1, double left, double top, double right, double bottom) {
        double t0 = 0;
        double t1 = 1;
        double dx = x1 - x0;
        double dy = y1 - y0;
        double[] p = {-dx, dx, -dy, dy};
        double[] q = {x0 - left, right - x0, y0 - top, bottom - y0};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) {
                if (q[i] < 0) {
                    return null;
                }
            } else {
                double r = q[i] / p[i];
                if (p[i] < 0) {
                    t0 = Math.max(t0, r);
                } else {
                    t1 = Math.min(t1, r);
                }
            }
        }
        if (t0 > t1) {
            return null;
        }
        return new double[] {x0 + t0 * dx, y0 + t0 * dy, x0 + t1 * dx, y0 + t1 * dy};
    }

    /** Where along a line its share {@code progress} (0..1) of the length lies. */
    static Optional<double[]> along(List<KingdomMap.Point> points, float progress) {
        if (points.isEmpty()) {
            return Optional.empty();
        }
        double total = 0;
        for (int i = 1; i < points.size(); i++) {
            total += Math.hypot(points.get(i).x() - points.get(i - 1).x(), points.get(i).z() - points.get(i - 1).z());
        }
        double wanted = total * progress;
        for (int i = 1; i < points.size(); i++) {
            var a = points.get(i - 1);
            var b = points.get(i);
            double leg = Math.hypot(b.x() - a.x(), b.z() - a.z());
            if (wanted <= leg && leg > 0) {
                double t = wanted / leg;
                return Optional.of(new double[] {a.x() + (b.x() - a.x()) * t + 0.5, a.z() + (b.z() - a.z()) * t + 0.5});
            }
            wanted -= leg;
        }
        var last = points.getLast();
        return Optional.of(new double[] {last.x() + 0.5, last.z() + 0.5});
    }

    private static void disc(GuiGraphics graphics, Scene scene, double cx, double cy, double radius, int colour) {
        int from = (int) Math.max(scene.top(), Math.floor(cy - radius));
        int to = (int) Math.min(scene.top() + scene.height(), Math.ceil(cy + radius));
        for (int y = from; y < to; y++) {
            double dy = y + 0.5 - cy;
            double half = Math.sqrt(Math.max(0, radius * radius - dy * dy));
            int x0 = (int) Math.max(scene.left(), Math.round(cx - half));
            int x1 = (int) Math.min(scene.left() + scene.width(), Math.round(cx + half));
            if (x1 > x0) {
                graphics.fill(x0, y, x1, y + 1, colour);
            }
        }
    }

    private static void ring(GuiGraphics graphics, Scene scene, double cx, double cy, double radius, int colour) {
        int steps = (int) Math.clamp(radius * 2 * Math.PI / 2, 12, 720);
        for (int i = 0; i < steps; i++) {
            double angle = i * 2 * Math.PI / steps;
            int x = (int) Math.floor(cx + Math.cos(angle) * radius);
            int y = (int) Math.floor(cy + Math.sin(angle) * radius);
            if (x >= scene.left() && y >= scene.top() && x < scene.left() + scene.width() && y < scene.top() + scene.height()) {
                graphics.fill(x, y, x + 1, y + 1, colour);
            }
        }
    }

    private static void box(GuiGraphics graphics, double x, double y, int width, int height, int colour) {
        int left = (int) Math.round(x);
        int top = (int) Math.round(y);
        graphics.fill(left, top, left + width, top + height, colour);
    }

    private static void dot(GuiGraphics graphics, double x, double y, int radius, int colour) {
        box(graphics, x - radius, y - radius, radius * 2 + 1, radius * 2 + 1, colour);
    }

    private static void diamond(GuiGraphics graphics, double x, double y, int radius, int colour) {
        for (int dy = -radius - 1; dy <= radius + 1; dy++) {
            int half = radius + 1 - Math.abs(dy);
            box(graphics, x - half, y + dy, half * 2 + 1, 1, OUTLINE);
        }
        for (int dy = -radius; dy <= radius; dy++) {
            int half = radius - Math.abs(dy);
            box(graphics, x - half, y + dy, half * 2 + 1, 1, colour);
        }
    }

    private static void flag(GuiGraphics graphics, double x, double y) {
        box(graphics, x, y - 8, 1, 9, OUTLINE);
        box(graphics, x + 1, y - 8, 5, 3, ROUTE);
    }

    private static void label(GuiGraphics graphics, Font font, String text, double x, double y, int colour) {
        if (text.isEmpty()) {
            return;
        }
        int width = font.width(text);
        graphics.drawString(font, text, (int) Math.round(x - width / 2.0), (int) Math.round(y), colour, true);
    }
}
