package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Node;
import com.devscafe.citymustgrow.ui.render.Canvas;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/**
 * A box of a kit screen that draws itself ({@link #drawSelf}), then its children, and may answer
 * the pointer: a click or a scroll reaches the deepest widget under it first ({@link #click},
 * {@link #scroll}); one with a tooltip shows it while the pointer is on it.
 */
public abstract class Widget extends Node {

    protected final Ui ui;
    private Supplier<List<Component>> tooltip;

    protected Widget(Ui ui) {
        this.ui = ui;
    }

    /** Draws this widget and, over it, its children. */
    public void draw(Canvas canvas, Pointer pointer) {
        drawSelf(canvas, pointer);
        drawChildren(canvas, pointer);
        if (tooltip != null && bounds().contains(pointer.x(), pointer.y())) {
            var lines = tooltip.get();
            if (lines != null && !lines.isEmpty()) {
                canvas.tooltip(lines, (int) pointer.x(), (int) pointer.y());
            }
        }
    }

    protected void drawSelf(Canvas canvas, Pointer pointer) {
    }

    protected void drawChildren(Canvas canvas, Pointer pointer) {
        for (var child : children()) {
            if (child instanceof Widget widget) {
                widget.draw(canvas, pointer);
            }
        }
    }

    /** A click on this widget (the pointer is in it); whether it took it. */
    public boolean click(double x, double y, int button) {
        return false;
    }

    /** The wheel turned over this widget ({@code amount} up is positive); whether it took it. */
    public boolean scroll(double x, double y, double amount) {
        return false;
    }

    /**
     * The pointer moved with its button held after this widget took the click
     * ({@link #click}): a thumb dragged, a board panned. Whether it took the drag.
     */
    public boolean drag(double x, double y, double dx, double dy) {
        return false;
    }

    /** The button that clicked this widget was let go. */
    public void release() {
    }

    /** Shown while the pointer is on this widget. */
    public <T extends Widget> T tooltip(Component text) {
        return tooltip(() -> text);
    }

    public <T extends Widget> T tooltip(Supplier<Component> text) {
        return tooltipLines(() -> {
            var line = text.get();
            return line == null ? List.of() : List.of(line);
        });
    }

    /** Several lines shown while the pointer is on this widget; none for no tooltip. */
    @SuppressWarnings("unchecked")
    public <T extends Widget> T tooltipLines(Supplier<List<Component>> lines) {
        tooltip = lines;
        return (T) this;
    }

    /** Where the pointer is, and whether its button is held. */
    public record Pointer(double x, double y, boolean held) {
    }
}
