package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.protocol.KingdomMap;
import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.render.GuiCanvas;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The kingdom's map in hand: dragged to look around, the wheel to come closer or go farther, a
 * click to march somewhere (a village if one is under the pointer), the right button to set a mark
 * (with shift, to take the nearest away). Hovering a village names it, its kingdom and level.
 */
final class MapWidget extends Widget {

    /** A click this close to a village (pixels) is on it. */
    private static final double PICK = 8;

    private final KingdomMaps maps;
    private double centerX;
    private double centerZ;
    private double scale = 1;
    private boolean dragged;
    private int pressed = -1;
    private double pressX;
    private double pressY;
    private double pointerX;
    private double pointerY;

    MapWidget(Ui ui, KingdomMaps maps, double centerX, double centerZ) {
        super(ui);
        this.maps = maps;
        this.centerX = centerX;
        this.centerZ = centerZ;
        tooltipLines(this::hovered);
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(120, 120);
    }

    MapView view() {
        var box = bounds();
        return MapView.north(centerX, centerZ, scale, box.x() + box.width() / 2.0, box.y() + box.height() / 2.0);
    }

    void centre(double x, double z) {
        centerX = x;
        centerZ = z;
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
        var death = player.getLastDeathLocation()
                .filter(place -> place.dimension().equals(minecraft.level.dimension()))
                .map(place -> new int[] {place.pos().getX(), place.pos().getZ()});
        maps.painter().paint(gui.graphics(), minecraft.font, new MapPainter.Scene(view(), box.x(), box.y(), box.width(),
                box.height(), maps.dimension(), player.getX(), player.getZ(), player.getYRot(), death, true));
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
            var world = view().toWorld(pressX, pressY);
            if (pressed == 0) {
                var place = placeAt(pressX, pressY);
                maps.state().marchTo(place.map(found -> new KingdomMapState.Destination(found.x(), found.z(), found.name()))
                        .orElse(new KingdomMapState.Destination((int) Math.floor(world[0]), (int) Math.floor(world[1]), "")));
            } else if (pressed == 1) {
                if (ui.shiftHeld()) {
                    maps.waypoints().removeNear(world[0], world[1], PICK / scale, maps.dimension());
                } else {
                    String name = Component.translatable("citymustgrow.map.waypoint", maps.waypoints().count() + 1).getString();
                    maps.waypoints().add(name, (int) Math.floor(world[0]), (int) Math.floor(world[1]), maps.dimension());
                }
            }
        }
        pressed = -1;
    }

    @Override
    public boolean scroll(double x, double y, double amount) {
        // Closer or farther about the pointer: what is under it stays under it.
        var before = view().toWorld(x, y);
        scale = view().zoomed(amount > 0 ? 1.25 : 0.8).scale();
        var after = view().toWorld(x, y);
        centerX += before[0] - after[0];
        centerZ += before[1] - after[1];
        return true;
    }

    private Optional<KingdomMap.Place> placeAt(double x, double y) {
        var view = view();
        return maps.state().map().places().stream()
                .filter(place -> {
                    var p = view.toScreen(place.x() + 0.5, place.z() + 0.5);
                    return Math.hypot(p[0] - x, p[1] - y) <= PICK;
                })
                .min(Comparator.comparingDouble(place -> {
                    var p = view.toScreen(place.x() + 0.5, place.z() + 0.5);
                    return Math.hypot(p[0] - x, p[1] - y);
                }));
    }

    private List<Component> hovered() {
        var lines = new ArrayList<Component>();
        var map = maps.state().map();
        placeAt(pointerX, pointerY).ifPresent(place -> {
            lines.add(Component.literal(place.name()));
            lines.add(Component.translatable("citymustgrow.map.level", place.level()));
            if (place.realm() >= 0 && place.realm() < map.realms().size()) {
                lines.add(Component.translatable(place.capital() ? "citymustgrow.map.capital_of" : "citymustgrow.map.realm",
                        map.realms().get(place.realm()).name()));
            }
            if (place.name().equals(map.home())) {
                lines.add(Component.translatable("citymustgrow.map.home"));
            }
        });
        return lines;
    }
}
