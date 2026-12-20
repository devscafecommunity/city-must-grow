package com.devscafe.citymustgrow.client.cartography;

import com.devscafe.citymustgrow.client.map.MapPainter;
import com.devscafe.citymustgrow.client.map.MapView;
import com.devscafe.citymustgrow.protocol.HandAct;
import com.devscafe.citymustgrow.protocol.HandView;
import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.render.GuiCanvas;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/**
 * The village's plan seen from above, on the explored land of the kingdom's map: the land's edge,
 * the zones (washed in their colours), the lots (outlined by what they hold; one ordered down is
 * crossed out), the roads, the pin and where the village would put the pinned building. The left
 * button does what the tool chosen says ({@link HandTool}); the right button drags the map, the
 * wheel brings it closer or farther.
 */
final class HandMap extends Widget {

    /** What the map keeps between builds of the window: where it looks, the tool, what is picked. */
    static final class State {
        double centerX;
        double centerZ;
        double scale = 2;
        boolean framed;
        HandTool tool = HandTool.SELECT;
        HandView.ZoneKind kind = HandView.ZoneKind.RESIDENTIAL;
        Optional<int[]> roadStart = Optional.empty();
        Optional<HandView.LotLine> selected = Optional.empty();
        Optional<String> choice = Optional.empty();
    }

    private final Supplier<HandView> view;
    private final State state;
    private final Consumer<HandAct> send;
    private final Optional<MapPainter> painter;
    private final String dimension;
    private int pressed = -1;
    private double pressX;
    private double pressY;
    private boolean dragged;
    private double pointerX = Double.NaN;
    private double pointerY = Double.NaN;

    HandMap(Ui ui, Supplier<HandView> view, State state, Consumer<HandAct> send, Optional<MapPainter> painter, String dimension) {
        super(ui);
        this.view = view;
        this.state = state;
        this.send = send;
        this.painter = painter;
        this.dimension = dimension;
        tooltipLines(this::hovered);
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(120, 80);
    }

    MapView mapView() {
        var box = bounds();
        return MapView.north(state.centerX, state.centerZ, state.scale, box.x() + box.width() / 2.0, box.y() + box.height() / 2.0);
    }

    /** Frames the village's land, once the map knows its size. */
    void frame() {
        var box = bounds();
        if (box.width() <= 0) {
            return;
        }
        var points = HandGeometry.framed(view.get());
        var middle = HandGeometry.centre(points);
        state.centerX = middle[0];
        state.centerZ = middle[1];
        state.scale = HandGeometry.fit(points, box.width(), box.height());
        state.framed = true;
    }

    /** The column under the pointer, while it is on the map. */
    Optional<int[]> pointerColumn() {
        return bounds().contains(pointerX, pointerY) ? Optional.of(column(pointerX, pointerY)) : Optional.empty();
    }

    private int[] column(double x, double y) {
        var world = mapView().toWorld(x, y);
        return new int[] {(int) Math.floor(world[0]), (int) Math.floor(world[1])};
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        pointerX = pointer.x();
        pointerY = pointer.y();
        if (!state.framed) {
            frame();
        }
        var box = bounds();
        canvas.clip(box);
        if (canvas instanceof GuiCanvas gui && painter.isPresent()) {
            painter.get().paintLand(gui.graphics(), new MapPainter.Scene(mapView(), box.x(), box.y(), box.width(), box.height(),
                    dimension, 0, 0, 0, Optional.empty(), false));
        } else {
            canvas.fill(box, MapPainter.UNEXPLORED);
        }
        var plan = view.get();
        plan.zones().forEach(zone -> zone(canvas, zone));
        edge(canvas, plan);
        plan.roads().forEach(road -> road(canvas, road));
        plan.lots().forEach(lot -> lot(canvas, lot));
        pin(canvas, plan);
        preview(canvas);
        canvas.unclip();
    }

    private Rect rect(int minX, int minZ, int maxX, int maxZ) {
        var a = mapView().toScreen(minX, minZ);
        var b = mapView().toScreen(maxX + 1, maxZ + 1);
        int x = (int) Math.floor(Math.min(a[0], b[0]));
        int y = (int) Math.floor(Math.min(a[1], b[1]));
        return new Rect(x, y, Math.max(1, (int) Math.ceil(Math.abs(b[0] - a[0]))), Math.max(1, (int) Math.ceil(Math.abs(b[1] - a[1]))));
    }

    private static void outline(Canvas canvas, Rect box, int argb) {
        canvas.line(box.x(), box.y(), box.right() - 1, box.y(), argb);
        canvas.line(box.x(), box.bottom() - 1, box.right() - 1, box.bottom() - 1, argb);
        canvas.line(box.x(), box.y(), box.x(), box.bottom() - 1, argb);
        canvas.line(box.right() - 1, box.y(), box.right() - 1, box.bottom() - 1, argb);
    }

    private void zone(Canvas canvas, HandView.ZoneLine zone) {
        var box = rect(zone.minX(), zone.minZ(), zone.maxX(), zone.maxZ());
        int colour = HandPalette.zone(zone.kind());
        canvas.fill(box, HandPalette.argb(0x60, colour));
        outline(canvas, box, HandPalette.argb(0xFF, colour));
    }

    private void edge(Canvas canvas, HandView plan) {
        int every = state.scale >= 1 ? 1 : 2;
        for (var column : plan.edge()) {
            if (Math.floorMod(column.x() + column.z(), every) != 0) {
                continue;
            }
            var at = mapView().toScreen(column.x() + 0.5, column.z() + 0.5);
            canvas.fill(new Rect((int) at[0], (int) at[1], 1, 1), HandPalette.argb(0xFF, HandPalette.EDGE));
        }
    }

    private void road(Canvas canvas, HandView.RoadLine road) {
        var a = mapView().toScreen(road.fromX() + 0.5, road.fromZ() + 0.5);
        var b = mapView().toScreen(road.toX() + 0.5, road.toZ() + 0.5);
        int steps = (int) Math.max(1, Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1])));
        int thick = Math.max(1, (int) Math.round(3 * state.scale / 2));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            int colour = t * 100 <= road.percent() ? HandPalette.argb(0xFF, HandPalette.ROAD) : HandPalette.argb(0xA0, HandPalette.ROAD);
            canvas.fill(new Rect((int) (a[0] + (b[0] - a[0]) * t) - thick / 2, (int) (a[1] + (b[1] - a[1]) * t) - thick / 2, thick, thick),
                    colour);
        }
    }

    private void lot(Canvas canvas, HandView.LotLine lot) {
        var box = rect(lot.x(), lot.z(), lot.x() + lot.width() - 1, lot.z() + lot.depth() - 1);
        int colour = HandPalette.lot(lot.kind());
        if (lot.kind() == HandView.LotKind.PROPOSED) {
            canvas.fill(box, HandPalette.argb(0x40, colour));
        } else {
            canvas.fill(box, HandPalette.argb(0x50, 0x202020));
        }
        outline(canvas, box, HandPalette.argb(0xFF, colour));
        if (lot.ordered()) {
            int steps = Math.min(box.width(), box.height());
            for (int i = 0; i < steps; i++) {
                canvas.fill(new Rect(box.x() + i, box.y() + i, 1, 1), HandPalette.argb(0xFF, HandPalette.DOOMED));
                canvas.fill(new Rect(box.right() - 1 - i, box.y() + i, 1, 1), HandPalette.argb(0xFF, HandPalette.DOOMED));
            }
        }
        if (state.selected.filter(picked -> same(picked, lot)).isPresent()) {
            outline(canvas, new Rect(box.x() - 1, box.y() - 1, box.width() + 2, box.height() + 2), HandPalette.argb(0xFF, HandPalette.SELECTED));
        }
    }

    static boolean same(HandView.LotLine a, HandView.LotLine b) {
        return a.x() == b.x() && a.z() == b.z() && a.kind() == b.kind();
    }

    private void pin(Canvas canvas, HandView plan) {
        var pin = plan.pin();
        if (!pin.pinned() || !(pin.spot() || pin.upgrade())) {
            return;
        }
        var at = mapView().toScreen((pin.spot() ? pin.x() : pin.lotX()) + 0.5, (pin.spot() ? pin.z() : pin.lotZ()) + 0.5);
        int x = (int) at[0];
        int y = (int) at[1];
        int colour = HandPalette.argb(0xFF, HandPalette.PIN);
        for (int r = 0; r <= 3; r++) {
            canvas.fill(new Rect(x - 3 + r, y - r, 7 - 2 * r, 1), colour);
            canvas.fill(new Rect(x - 3 + r, y + r, 7 - 2 * r, 1), colour);
        }
        canvas.fill(new Rect(x, y - 8, 1, 6), HandPalette.argb(0xFF, 0x302010));
    }

    /** The zone being dragged, or the road's first end. */
    private void preview(Canvas canvas) {
        if (state.tool == HandTool.ZONE && pressed == 0 && dragged) {
            var a = column(pressX, pressY);
            var b = column(pointerX, pointerY);
            var box = rect(Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1]));
            canvas.fill(box, HandPalette.argb(0x50, HandPalette.zone(state.kind)));
            outline(canvas, box, HandPalette.argb(0xFF, HandPalette.SELECTED));
        }
        state.roadStart.ifPresent(start -> {
            var at = mapView().toScreen(start[0] + 0.5, start[1] + 0.5);
            canvas.fill(new Rect((int) at[0] - 2, (int) at[1] - 2, 5, 5), HandPalette.argb(0xFF, HandPalette.ROAD));
            if (bounds().contains(pointerX, pointerY)) {
                canvas.line((int) at[0], (int) at[1], (int) at[0], (int) pointerY, HandPalette.argb(0x80, HandPalette.ROAD));
                canvas.line((int) at[0], (int) pointerY, (int) pointerX, (int) pointerY, HandPalette.argb(0x80, HandPalette.ROAD));
            }
        });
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
        if (Math.hypot(x - pressX, y - pressY) > 2) {
            dragged = true;
        }
        pointerX = x;
        pointerY = y;
        if (pressed == 1 || pressed == 0 && state.tool == HandTool.SELECT && dragged) {
            state.centerX -= dx / state.scale;
            state.centerZ -= dy / state.scale;
        }
        return true;
    }

    @Override
    public void release() {
        if (pressed == 0) {
            leftUp();
        }
        pressed = -1;
        dragged = false;
    }

    /** What the left button does, by tool, where it was pressed (and let go, for a zone). */
    private void leftUp() {
        var at = column(pressX, pressY);
        var plan = view.get();
        switch (state.tool) {
            case SELECT -> {
                if (!dragged) {
                    state.selected = HandGeometry.lotAt(plan, at[0], at[1]);
                }
            }
            case ZONE -> {
                if (dragged) {
                    var to = column(pointerX, pointerY);
                    send.accept(HandAct.markZone(state.kind, at[0], at[1], to[0], to[1]));
                }
            }
            case ERASE -> HandGeometry.zoneAt(plan, at[0], at[1]).ifPresent(zone -> send.accept(HandAct.clearZone(at[0], at[1])));
            case SPOT -> state.choice.ifPresent(building -> send.accept(HandAct.pin(building, true, at[0], at[1])));
            case ROAD -> {
                if (state.roadStart.isEmpty()) {
                    state.roadStart = Optional.of(at);
                } else {
                    var start = state.roadStart.get();
                    state.roadStart = Optional.empty();
                    send.accept(HandAct.road(start[0], start[1], at[0], at[1]));
                }
            }
        }
    }

    @Override
    public boolean scroll(double x, double y, double amount) {
        var before = mapView().toWorld(x, y);
        state.scale = HandGeometry.zoomed(state.scale, amount > 0 ? 1 : -1);
        var after = mapView().toWorld(x, y);
        state.centerX += before[0] - after[0];
        state.centerZ += before[1] - after[1];
        return true;
    }

    /** The lot or zone under the pointer, named. */
    private List<Component> hovered() {
        return pointerColumn().map(at -> {
            var plan = view.get();
            var lot = HandGeometry.lotAt(plan, at[0], at[1]);
            if (lot.isPresent()) {
                return List.of(HandScreen.buildingName(lot.get().building()),
                        Component.translatable("citymustgrow.hand.lot." + lot.get().kind().name().toLowerCase(java.util.Locale.ROOT)));
            }
            return HandGeometry.zoneAt(plan, at[0], at[1])
                    .map(zone -> List.<Component>of(HandScreen.zoneName(zone.kind())))
                    .orElse(List.of());
        }).orElse(List.of());
    }
}
