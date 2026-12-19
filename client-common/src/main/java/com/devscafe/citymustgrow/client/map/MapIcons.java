package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import net.minecraft.network.chat.Component;

/**
 * The map's icons in the kit's screens: an icon alone (the legend, the list of missions) and a
 * layer's toggle (its icon, its name, a box ticked while it shows; greyed while it does not, its
 * whole description in the tooltip).
 */
final class MapIcons {

    /** Rows of the map's side panel. */
    static final int ROW = 11;
    private static final int GREY = 0xFF8A8070;

    private MapIcons() {
    }

    /** Draws {@code icon} in a kit canvas, centered on the point. */
    static void draw(Canvas canvas, MarkerIcon icon, int cx, int cy, int argb) {
        icon.draw((x, y, width, height, colour) -> canvas.fill(new Rect(x, y, width, height), colour), cx, cy, argb);
    }

    /** An icon, {@link MarkerIcon#TOKEN} pixels a side. */
    static Widget icon(Ui ui, MarkerIcon icon, IntSupplier argb) {
        return new Icon(ui, icon, argb);
    }

    static Widget toggle(Ui ui, MapLayer layer, BooleanSupplier on, Consumer<Boolean> set) {
        return new Toggle(ui, layer, on, set).tooltip(Component.translatable("citymustgrow.map.layer." + layer.key() + ".tip"));
    }

    /** A wooden button with an icon on it (centre on me, frame all), its words in the tooltip. */
    static Widget button(Ui ui, MarkerIcon icon, int argb, Component tip, Runnable press) {
        return new IconButton(ui, icon, argb, press).tooltip(tip);
    }

    private static final class IconButton extends Widget {

        private final MarkerIcon icon;
        private final int argb;
        private final Runnable press;

        IconButton(Ui ui, MarkerIcon icon, int argb, Runnable press) {
            super(ui);
            this.icon = icon;
            this.argb = argb;
            this.press = press;
        }

        @Override
        protected Size content(int maxWidth) {
            return new Size(Button.HEIGHT, Button.HEIGHT);
        }

        @Override
        protected void drawSelf(Canvas canvas, Pointer pointer) {
            var box = bounds();
            boolean hover = box.contains(pointer.x(), pointer.y());
            canvas.frame(hover && pointer.held() ? Frame.BUTTON_PRESSED : hover ? Frame.BUTTON_HOVER : Frame.BUTTON, box);
            MapIcons.draw(canvas, icon, box.x() + box.width() / 2, box.y() + box.height() / 2, argb);
        }

        @Override
        public boolean click(double x, double y, int button) {
            if (button != 0) {
                return false;
            }
            press.run();
            return true;
        }
    }

    /** A section's bar: its name on wood, open or shut, a click opens it. */
    static Widget header(Ui ui, Component name, boolean open, Runnable press) {
        return new Header(ui, name, open, press);
    }

    private static final class Header extends Widget {

        static final int HEIGHT = 12;
        private final Component name;
        private final boolean open;
        private final Runnable press;

        Header(Ui ui, Component name, boolean open, Runnable press) {
            super(ui);
            this.name = name;
            this.open = open;
            this.press = press;
            minSize(0, HEIGHT);
        }

        @Override
        protected Size content(int maxWidth) {
            return new Size(ui.font().width(name) + 14, HEIGHT);
        }

        @Override
        protected void drawSelf(Canvas canvas, Pointer pointer) {
            var box = bounds();
            boolean hover = box.contains(pointer.x(), pointer.y());
            canvas.frame(open ? Frame.BUTTON_PRESSED : hover ? Frame.BUTTON_HOVER : Frame.BUTTON, box);
            int y = box.y() + (box.height() - 8) / 2;
            // A small wedge: down while open, right while shut.
            int x = box.x() + 4;
            for (int i = 0; i < 3; i++) {
                var line = open ? new Rect(x + i, y + 2 + i, 5 - i * 2, 1) : new Rect(x + i, y + 1 + i, 1, 5 - i * 2);
                canvas.fill(line, 0xFFF4E7C8);
            }
            canvas.text(name, box.x() + 11, y, Tone.ON_WOOD);
        }

        @Override
        public boolean click(double x, double y, int button) {
            if (button != 0 || open) {
                return false;
            }
            press.run();
            return true;
        }
    }

    private static final class Icon extends Widget {

        private final MarkerIcon icon;
        private final IntSupplier argb;

        Icon(Ui ui, MarkerIcon icon, IntSupplier argb) {
            super(ui);
            this.icon = icon;
            this.argb = argb;
        }

        @Override
        protected Size content(int maxWidth) {
            return new Size(MarkerIcon.TOKEN, MarkerIcon.TOKEN);
        }

        @Override
        protected void drawSelf(Canvas canvas, Pointer pointer) {
            var box = bounds();
            MapIcons.draw(canvas, icon, box.x() + box.width() / 2, box.y() + box.height() / 2, argb.getAsInt());
        }
    }

    private static final class Toggle extends Widget {

        private static final int BOX = 7;
        private final MapLayer layer;
        private final Component label;
        private final BooleanSupplier on;
        private final Consumer<Boolean> set;

        Toggle(Ui ui, MapLayer layer, BooleanSupplier on, Consumer<Boolean> set) {
            super(ui);
            this.layer = layer;
            this.label = Component.translatable("citymustgrow.map.layer." + layer.key());
            this.on = on;
            this.set = set;
            minSize(0, ROW);
        }

        @Override
        protected Size content(int maxWidth) {
            return new Size(MarkerIcon.TOKEN + 3 + ui.font().width(label) + 3 + BOX, ROW);
        }

        @Override
        protected void drawSelf(Canvas canvas, Pointer pointer) {
            var box = bounds();
            boolean shown = on.getAsBoolean();
            boolean hover = box.contains(pointer.x(), pointer.y());
            if (hover) {
                canvas.fill(box, 0x20000000);
            }
            int cy = box.y() + box.height() / 2;
            MapIcons.draw(canvas, layer.icon(), box.x() + MarkerIcon.TOKEN / 2 + 1, cy, shown ? layerColour(layer) : GREY);
            int textX = box.x() + MarkerIcon.TOKEN + 3;
            canvas.clip(new Rect(textX, box.y(), Math.max(0, box.right() - BOX - 2 - textX), box.height()));
            canvas.text(label, textX, cy - 3, shown ? (hover ? Tone.ACCENT : Tone.INK) : Tone.MUTED);
            canvas.unclip();
            canvas.frame(shown ? Frame.CHECK_ON : Frame.CHECK, new Rect(box.right() - BOX, cy - BOX / 2, BOX, BOX));
        }

        @Override
        public boolean click(double x, double y, int button) {
            if (button != 0) {
                return false;
            }
            set.accept(!on.getAsBoolean());
            return true;
        }
    }

    /** The colour a layer's toggle shows its icon in: its first kind's, or a plain ink. */
    static int layerColour(MapLayer layer) {
        return 0xFF000000 | MarkerKinds.all().stream().filter(kind -> kind.layer() == layer).findFirst().map(MarkerKind::colour)
                .orElse(LAYER_INK.getOrDefault(layer, 0x7A6A50));
    }

    /** Layers with no marker of their own: the colours of what they draw. */
    private static final java.util.Map<MapLayer, Integer> LAYER_INK = java.util.Map.of(MapLayer.TERRAIN, 0x6E9A40,
            MapLayer.REALMS, 0xB04030, MapLayer.ROADS, 0xB08850, MapLayer.ROUTE, 0xE03030);
}
