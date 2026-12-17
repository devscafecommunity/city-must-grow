package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import net.minecraft.network.chat.Component;

/** A short word on a seal: a state, a count. */
public final class Badge extends Widget {

    private final Component text;
    private final Tone tone;

    Badge(Ui ui, Component text, Tone tone) {
        super(ui);
        this.text = text;
        this.tone = tone;
        padding(ui.theme().inside(Frame.BADGE));
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(ui.font().width(text), ui.lineHeight() - 1);
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        var box = bounds();
        canvas.frame(Frame.BADGE, box);
        canvas.text(text, box.x() + padding().left(), box.y() + padding().top(), tone);
    }
}
