package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import java.util.Optional;

/** A box that lays out its children, on a frame of the theme or on nothing. */
public final class Box extends Widget {

    private final Optional<Frame> frame;

    Box(Ui ui, Optional<Frame> frame) {
        super(ui);
        this.frame = frame;
        frame.ifPresent(found -> padding(ui.theme().inside(found)));
    }

    public Optional<Frame> frame() {
        return frame;
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        frame.ifPresent(found -> canvas.frame(found, bounds()));
    }
}
