package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;

/** A box to tick and its label: on or off, clicked anywhere on it. */
public final class Check extends Widget {

    static final int BOX = 9;

    private final Component label;
    private final BooleanSupplier on;
    private final Consumer<Boolean> set;

    Check(Ui ui, Component label, BooleanSupplier on, Consumer<Boolean> set) {
        super(ui);
        this.label = label;
        this.on = on;
        this.set = set;
        minSize(0, Button.HEIGHT);
    }

    public boolean on() {
        return on.getAsBoolean();
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(BOX + ui.theme().spacing().small() + ui.font().width(label), BOX);
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        var box = bounds();
        int top = box.y() + (box.height() - BOX) / 2;
        canvas.frame(on() ? Frame.CHECK_ON : Frame.CHECK, new Rect(box.x(), top, BOX, BOX));
        canvas.text(label, box.x() + BOX + ui.theme().spacing().small(), top + 1,
                box.contains(pointer.x(), pointer.y()) ? Tone.ACCENT : Tone.INK);
    }

    @Override
    public boolean click(double x, double y, int button) {
        if (button != 0) {
            return false;
        }
        ui.clickSound().run();
        set.accept(!on());
        return true;
    }
}
