package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.render.GuiCanvas;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The kingdom's map in hand: dragged to look around, the wheel to come closer or go farther a
 * step at a time ({@link MapZoom}); a click on a marker picks it (its card shows what it is and what
 * can be done with it), a click on the land marches there; the right button sets a mark (with
 * shift, takes the nearest away). Hovering a marker shows its tooltip.
 */
final class MapWidget extends Widget {

    /** A click this close to a marker (pixels) is on it. */
    static final double PICK = 7;

    private final KingdomMaps maps;
    private final Consumer<Optional<String>> picked;
    private double centerX;
    private double centerZ;
    private double scale = 2;
    private Optional<String> selected = Optional.empty();
    private boolean dragged;
    private int pressed = -1;
    private double pressX;
    private double pressY;
    private double pointerX = Double.NaN;
    private double pointerY = Double.NaN;
    /** What a click (not a drag) does, by mouse button. */
    private final java.util.Map<Integer, Consumer<double[]>> clicks = java.util.Map.of(0, this::leftClick, 1, this::rightClick);

    MapWidget(Ui ui, KingdomMaps maps, double centerX, double centerZ, Consumer<Optional<String>> picked) {
        super(ui);
        this.maps = maps;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.picked = picked;
        tooltipLines(this::hovered);
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(120, 80);
    }

    MapView view() {
        var box = bounds();
        return MapView.north(centerX, centerZ, scale, box.x() + box.width() / 2.0, box.y() + box.height() / 2.0);
    }

    double scale() {
        return scale;
    }

    void centre(double x, double z) {
        centerX = x;
        centerZ = z;
    }

    /** At least {@code closeness} pixels a block (a step of the zoom). */
    void atLeast(double closeness) {
        scale = Math.max(scale, MapZoom.by(closeness, 0));
    }

    /** One step closer ({@code steps} above 0) or farther, about the middle. */
    void zoom(int steps) {
        scale = MapZoom.by(scale, steps);
    }

    /**
     * Frames {@code points} ({@code [x, z]}) in the part of the map left clear between {@code top}
     * and {@code bottom} pixels taken by what lies over it (the zoom bar, the status line).
     */
    void frame(List<double[]> points, int top, int bottom) {
        var box = bounds();
        var frame = MapFraming.fit(points, box.width(), Math.max(1, box.height() - top - bottom));
        scale = frame.scale();
        centerX = frame.centerX();
        centerZ = frame.centerZ() - (top - bottom) / 2.0 / scale;
    }

    Optional<String> selected() {
        return selected;
    }

    /** Picks the marker of {@code key} (or none), as a click on it does. */
    void select(Optional<String> key) {
        selected = key;
        picked.accept(key);
    }

    /** The markers shown now. */
    List<MapMarker> markers() {
        return maps.painter().markers(maps.dimension(), death(), scale);
    }

    /** The world column under the pointer, while it is on the map. */
    Optional<double[]> pointerWorld() {
        return bounds().contains(pointerX, pointerY) ? Optional.of(view().toWorld(pointerX, pointerY)) : Optional.empty();
    }

    private static Optional<int[]> death() {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return Optional.empty();
        }
        return minecraft.player.getLastDeathLocation()
                .filter(place -> place.dimension().equals(minecraft.level.dimension()))
                .map(place -> new int[] {place.pos().getX(), place.pos().getZ()});
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        pointerX = pointer.x();
        pointerY = pointer.y();
        if (!(canvas instanceof GuiCanvas gui)) {
            return;
        }
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return;
        }
        var box = bounds();
        maps.painter().paint(gui.graphics(), minecraft.font, new MapPainter.Scene(view(), box.x(), box.y(), box.width(),
                box.height(), maps.dimension(), player.getX(), player.getZ(), player.getYRot(), death(), true, selected));
    }

    @Override
    public boolean click(double x, double y, int button) {
        pressed = button;
        pressX = x;
        pressY = y;
        dragged = false;
        return true;
    }

    @Override
    public boolean drag(double x, double y, double dx, double dy) {
        if (Math.hypot(x - pressX, y - pressY) > 3) {
            dragged = true;
        }
        if (dragged && pressed == 0) {
            var moved = view().panned(dx, dy);
            centerX = moved.centerX();
            centerZ = moved.centerZ();
        }
        return true;
    }

    @Override
    public void release() {
        if (!dragged) {
            clicks.getOrDefault(pressed, world -> { }).accept(view().toWorld(pressX, pressY));
        }
        pressed = -1;
    }

    /** On a marker: picks it; on the land: marches there, and nothing is picked. */
    private void leftClick(double[] world) {
        var marker = MapMarkers.at(markers(), view(), pressX, pressY, PICK);
        if (marker.isPresent()) {
            select(Optional.of(marker.get().key()));
            return;
        }
        select(Optional.empty());
        maps.state().marchTo(new KingdomMapState.Destination((int) Math.floor(world[0]), (int) Math.floor(world[1]), ""));
    }

    private void rightClick(double[] world) {
        if (ui.shiftHeld()) {
            maps.waypoints().removeNear(world[0], world[1], PICK / scale, maps.dimension());
            return;
        }
        String name = Component.translatable("citymustgrow.map.waypoint", maps.waypoints().count() + 1).getString();
        maps.waypoints().add(name, (int) Math.floor(world[0]), (int) Math.floor(world[1]), maps.dimension());
    }

    @Override
    public boolean scroll(double x, double y, double amount) {
        // A step closer or farther about the pointer: what is under it stays under it.
        var before = view().toWorld(x, y);
        scale = MapZoom.by(scale, amount > 0 ? 1 : -1);
        var after = view().toWorld(x, y);
        centerX += before[0] - after[0];
        centerZ += before[1] - after[1];
        return true;
    }

    private List<Component> hovered() {
        if (!bounds().contains(pointerX, pointerY)) {
            return List.of();
        }
        return MapMarkers.at(markers(), view(), pointerX, pointerY, PICK).map(MapMarker::tooltip).orElse(List.of());
    }
}
