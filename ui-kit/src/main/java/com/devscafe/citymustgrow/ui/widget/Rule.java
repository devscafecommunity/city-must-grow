package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;

/** A thin line of ink across its box: between sections, under a header. */
public final class Rule extends Widget {

    Rule(Ui ui) {
        super(ui);
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(0, 1);
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        var box = bounds();
        canvas.fill(new Rect(box.x(), box.y() + box.height() / 2, box.width(), 1), ui.theme().rule());
    }
}
