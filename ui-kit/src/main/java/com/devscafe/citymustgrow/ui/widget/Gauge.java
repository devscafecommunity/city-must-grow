package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/** How full something is, from 0 to 1, as a bar in a trough: green, red or gold by its tone. */
public final class Gauge extends Widget {

    static final int HEIGHT = 7;

    private final DoubleSupplier value;
    private final Supplier<Tone> tone;

    Gauge(Ui ui, DoubleSupplier value, Supplier<Tone> tone) {
        super(ui);
        this.value = value;
        this.tone = tone;
    }

    public double value() {
        return Math.max(0, Math.min(1, value.getAsDouble()));
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(24, HEIGHT);
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        var box = bounds();
        canvas.frame(Frame.GAUGE, box);
        var inside = box.inset(ui.theme().inside(Frame.GAUGE));
        int filled = (int) Math.round(inside.width() * value());
        if (filled > 0) {
            var fill = switch (tone.get()) {
                case ALARM -> Frame.GAUGE_ALARM;
                case GOOD -> Frame.GAUGE_GOOD;
                default -> Frame.GAUGE_ACCENT;
            };
            canvas.frame(fill, new Rect(inside.x(), inside.y(), filled, inside.height()));
        }
    }
}
