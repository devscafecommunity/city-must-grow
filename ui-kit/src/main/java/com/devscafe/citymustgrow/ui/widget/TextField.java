package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * A line to type in, on pressed-in parchment: the game's own text box (focus, cursor, selection,
 * pasting), placed where the layout puts this widget by its screen ({@link KitScreen}).
 */
public final class TextField extends Widget {

    private final EditBox box;
    private final Component hint;

    TextField(Ui ui, Component hint, String value, Consumer<String> changed) {
        super(ui);
        box = new EditBox(ui.font(), 0, 0, 10, Button.HEIGHT, hint);
        box.setBordered(false);
        box.setTextShadow(false);
        // The hint is drawn by this widget, in the theme's muted ink and without a shadow: the
        // game's own hint is shadowed, and smudges on parchment.
        this.hint = hint;
        box.setValue(value);
        box.setTextColor(ui.theme().color(Tone.INK));
        box.setResponder(changed);
        padding(ui.theme().inside(Frame.INSET));
        minSize(0, Button.HEIGHT);
    }

    /** The game's text box behind it; its screen adds it, and places it after every layout. */
    public EditBox box() {
        return box;
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(40, ui.lineHeight());
    }

    /** Puts the text box where the layout put this widget. */
    void place() {
        var inside = bounds().inset(padding());
        box.setX(inside.x());
        box.setY(bounds().y() + (bounds().height() - ui.lineHeight()) / 2);
        box.setWidth(Math.max(1, inside.width()));
        box.setHeight(ui.lineHeight());
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        canvas.frame(Frame.INSET, bounds());
        if (box.getValue().isEmpty() && !box.isFocused()) {
            canvas.text(hint, box.getX(), box.getY(), Tone.MUTED);
        }
    }
}
