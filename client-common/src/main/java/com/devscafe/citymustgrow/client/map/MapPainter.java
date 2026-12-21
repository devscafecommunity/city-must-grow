package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.client.quest.QuestWords;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * Draws the kingdom's map into a box of the screen, for the minimap and for the map in hand alike:
 * the land explored, then the kingdoms' lands, the roads, the caravans' routes and the march the
 * player set, then every marker ({@link MapMarkers}: villages, caravans, parties, players, marks,
 * bed and last death, missions) by its kind's look, their name plates (the map in hand only, none
 * over another), and the player last of all. Lines and marks are drawn in screen space (so they stay crisp whatever the zoom), the
 * land as textures turned and scaled with the view.
 */
public final class MapPainter {

    public static final int UNEXPLORED = 0xFF2B2520;
    private static final int GRID = 0x14FFFFFF;
    private static final int ROAD = 0xFFB08850;
    private static final int ROAD_EDGE = 0xFF5A4028;
    private static final int TRADE = 0xFFE0A030;
    private static final int ROUTE = 0xFFFF3030;
    private static final int SELF = 0xFFFFFFFF;
    private static final int OUTLINE = 0xFF000000;
    private static final int LAND_LINE = 0xC0FFFFFF;
    private static final int PLATE = 0xC0201810;
    private static final int PLATE_TEXT = 0xFFF0E6D2;
    private static final int SELECTED = 0xFFFFFFFF;
    private static final int TRACKED = 0xFFFFD040;
    /** The quest line from a mission's seal to its next: faint, dotted. */
    private static final int QUEST_LINE = 0xA0FFFFFF;

    /**
     * What to draw.
     *
     * @param labels   whether names are shown (the map in hand) or not (the minimap)
     * @param selected the key of the marker picked on the map in hand, if any
     */
    public record Scene(MapView view, int left, int top, int width, int height, String dimension, double selfX, double selfZ,
                        float selfYaw, Optional<int[]> death, boolean labels, Optional<String> selected) {

        public Scene(MapView view, int left, int top, int width, int height, String dimension, double selfX, double selfZ,
                     float selfYaw, Optional<int[]> death, boolean labels) {
            this(view, left, top, width, height, dimension, selfX, selfZ, selfYaw, death, labels, Optional.empty());
        }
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

    /** The markers of {@code scene} whose layers are shown, the lowest first. */
    public List<MapMarker> markers(String dimension, Optional<int[]> death) {
        return MapMarkers.of(new MapMarkers.Context(state.map(), waypoints.in(dimension), death, QuestWords::of)).stream()
                .filter(marker -> settings.shows(marker.kind().layer())).toList();
    }

    /** The markers shown at {@code scale} pixels per block: a layer read only closer in is left out farther away. */
    public List<MapMarker> markers(String dimension, Optional<int[]> death, double scale) {
        return markers(dimension, death).stream().filter(marker -> marker.kind().layer().readsAt(scale)).toList();
    }

    public void paint(GuiGraphics graphics, Font font, Scene scene) {
        int right = scene.left() + scene.width();
        int bottom = scene.top() + scene.height();
        graphics.enableScissor(scene.left(), scene.top(), right, bottom);
        graphics.fill(scene.left(), scene.top(), right, bottom, UNEXPLORED);
        var map = state.map();
        if (settings.shows(MapLayer.TERRAIN)) {
            terrain(graphics, scene);
        }
        if (scene.labels()) {
            grid(graphics, scene);
        }
        if (settings.shows(MapLayer.REALMS) || settings.shows(MapLayer.VILLAGES)) {
            lands(graphics, scene, map);
        }
        if (settings.shows(MapLayer.ROADS)) {
            for (var road : map.roads()) {
                polyline(graphics, scene, road.points(), ROAD_EDGE, 3, 0);
                polyline(graphics, scene, road.points(), ROAD, 1, 0);
            }
        }
        if (settings.shows(MapLayer.TRADE)) {
            for (var trade : map.trade()) {
                polyline(graphics, scene, trade.way().points(), TRADE, 1, 4);
            }
        }
        if (settings.shows(MapLayer.ROUTE)) {
            state.route().ifPresent(route -> {
                var points = route.points().stream().map(point -> new KingdomMap.Point(point.x(), point.z())).toList();
                polyline(graphics, scene, points, ROUTE, 2, 3);
            });
        }
        var markers = markers(scene.dimension(), scene.death(), scene.view().scale());
        questLines(graphics, scene, markers);
        PixelSink sink = (x, y, width, height, argb) -> graphics.fill(x, y, x + width, y + height, argb);
        var view = scene.view();
        var tracked = state.tracked().map(MapMarkers::questKey);
        for (var marker : markers) {
            var p = MapMarkers.onScreen(marker, view);
            int x = (int) Math.round(p[0]);
            int y = (int) Math.round(p[1]);
            ring(sink, marker, x, y, scene.selected(), SELECTED);
            ring(sink, marker, x, y, tracked, TRACKED);
            marker.kind().icon().draw(sink, x, y, marker.colour());
        }
        if (scene.labels()) {
            plates(graphics, font, scene, markers);
        }
        self(graphics, scene);
        graphics.disableScissor();
    }

    /** A frame round a marker whose key is {@code key}. */
    private static void ring(PixelSink sink, MapMarker marker, int x, int y, Optional<String> key, int colour) {
        if (key.filter(marker.key()::equals).isEmpty()) {
            return;
        }
        int half = marker.kind().icon().side() / 2 + 2;
        sink.fill(x - half, y - half, half * 2 + 1, 1, colour);
        sink.fill(x - half, y + half, half * 2 + 1, 1, colour);
        sink.fill(x - half, y - half, 1, half * 2 + 1, colour);
        sink.fill(x + half, y - half, 1, half * 2 + 1, colour);
    }

    /** The places of one mission joined, faint and dotted, so its people read as one errand. */
    private static void questLines(GuiGraphics graphics, Scene scene, List<MapMarker> markers) {
        var byKey = new java.util.LinkedHashMap<String, List<MapMarker>>();
        markers.stream().filter(marker -> marker.key().startsWith("quest:"))
                .forEach(marker -> byKey.computeIfAbsent(marker.key(), key -> new java.util.ArrayList<>()).add(marker));
        for (var group : byKey.values()) {
            for (int i = 1; i < group.size(); i++) {
                var a = MapMarkers.onScreen(group.get(i - 1), scene.view());
                var b = MapMarkers.onScreen(group.get(i), scene.view());
                line(graphics, scene, a[0], a[1], b[0], b[1], QUEST_LINE, 1, 2);
            }
        }
    }

    /** The names, on their plates, the most important first and none over another. */
    private static void plates(GuiGraphics graphics, Font font, Scene scene, List<MapMarker> markers) {
        var wanted = new java.util.ArrayList<PlateLayout.Plate>();
        for (int i = 0; i < markers.size(); i++) {
            var marker = markers.get(i);
            var text = marker.label().getString();
            if (marker.kind().plate() == MarkerKind.Plate.NONE || text.isEmpty()) {
                continue;
            }
            var p = MapMarkers.onScreen(marker, scene.view());
            int width = font.width(text) + 6;
            wanted.add(new PlateLayout.Plate((int) Math.round(p[0] - width / 2.0), (int) Math.round(p[1]) + marker.kind().icon().side() / 2 + 2,
                    width, font.lineHeight + 2, marker.kind().order(), i));
        }
        for (var plate : PlateLayout.place(wanted)) {
            var marker = markers.get(plate.index());
            var text = marker.label().getString();
            switch (marker.kind().plate()) {
                case BANNER -> {
                    graphics.fill(plate.x(), plate.y(), plate.x() + plate.width(), plate.y() + plate.height(), PLATE);
                    graphics.fill(plate.x(), plate.y(), plate.x() + plate.width(), plate.y() + 1, marker.colour());
                    graphics.drawString(font, text, plate.x() + 3, plate.y() + 2, PLATE_TEXT, false);
                }
                case NAME -> graphics.drawString(font, text, plate.x() + 3, plate.y() + 2, marker.colour(), true);
                case NONE -> { }
            }
        }
    }

    /** Faint lines every region (256 blocks), so distances read at a glance. */
    private static void grid(GuiGraphics graphics, Scene scene) {
        var view = scene.view();
        if (view.turn() != 0) {
            return;
        }
        var from = view.toWorld(scene.left(), scene.top());
        var to = view.toWorld(scene.left() + scene.width(), scene.top() + scene.height());
        for (int x = TerrainRegion.of((int) Math.floor(from[0])) + 1; x <= TerrainRegion.of((int) Math.floor(to[0])); x++) {
            int sx = (int) Math.round(view.toScreen(x * TerrainRegion.SIDE, 0)[0]);
            graphics.fill(sx, scene.top(), sx + 1, scene.top() + scene.height(), GRID);
        }
        for (int z = TerrainRegion.of((int) Math.floor(from[1])) + 1; z <= TerrainRegion.of((int) Math.floor(to[1])); z++) {
            int sy = (int) Math.round(view.toScreen(0, z * TerrainRegion.SIDE)[1]);
            graphics.fill(scene.left(), sy, scene.left() + scene.width(), sy + 1, GRID);
        }
    }

    /** The explored land alone under {@code scene}, nothing on it: the Cartographer's Hand draws its plan over it. */
    public void paintLand(GuiGraphics graphics, Scene scene) {
        graphics.fill(scene.left(), scene.top(), scene.left() + scene.width(), scene.top() + scene.height(), UNEXPLORED);
        terrain(graphics, scene);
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
            if (settings.shows(MapLayer.REALMS) && place.realm() >= 0 && place.realm() < map.realms().size()) {
                int colour = map.realms().get(place.realm()).color();
                disc(graphics, scene, p[0], p[1], radius, 0x40000000 | colour);
                ring(graphics, scene, p[0], p[1], radius, 0xFF000000 | colour);
            } else if (settings.shows(MapLayer.VILLAGES)) {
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
}
