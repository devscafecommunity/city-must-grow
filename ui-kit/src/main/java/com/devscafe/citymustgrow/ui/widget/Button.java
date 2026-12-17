package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/** A wooden button: its label in the middle, pressed in while held, greyed while it cannot be used. */
public final class Button extends Widget {

    /** Its least height: room for the label in the frame. */
    public static final int HEIGHT = 16;

    private final Supplier<Component> label;
    private final Runnable press;
    private BooleanSupplier enabled = () -> true;

    Button(Ui ui, Supplier<Component> label, Runnable press) {
        super(ui);
        this.label = label;
        this.press = press;
        padding(ui.theme().inside(Frame.BUTTON));
        minSize(0, HEIGHT);
    }

    public Button enabled(BooleanSupplier when) {
        enabled = when;
        return this;
    }

    public boolean isEnabled() {
        return enabled.getAsBoolean();
    }

    public Component label() {
        return label.get();
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(ui.font().width(label.get()), ui.lineHeight() - 1);
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        var box = bounds();
        boolean on = box.contains(pointer.x(), pointer.y());
        boolean usable = isEnabled();
        var frame = !usable ? Frame.BUTTON_DISABLED : on && pointer.held() ? Frame.BUTTON_PRESSED
                : on ? Frame.BUTTON_HOVER : Frame.BUTTON;
        canvas.frame(frame, box);
        var text = label.get();
        int width = Math.min(ui.font().width(text), box.width() - ui.theme().inside(frame).horizontal());
        int down = frame == Frame.BUTTON_PRESSED ? 1 : 0;
        canvas.clip(box);
        canvas.text(text, box.x() + (box.width() - width) / 2, box.y() + (box.height() - ui.lineHeight() + 2) / 2 + down,
                usable ? Tone.ON_WOOD : Tone.MUTED);
        canvas.unclip();
    }

    @Override
    public boolean click(double x, double y, int button) {
        if (button != 0 || !isEnabled()) {
            return false;
        }
        ui.clickSound().run();
        press.run();
        return true;
    }
}
