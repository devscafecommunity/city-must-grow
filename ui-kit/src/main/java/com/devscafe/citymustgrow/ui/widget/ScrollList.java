package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Layout;
import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Rows of the same height on pressed-in parchment, scrolled with the wheel or by dragging its thumb;
 * only the rows in sight are built and drawn, so a list may be as long as the village. Each row is a
 * widget built from its item ({@code row}), laid out in the row's box; a row the pointer is on is
 * lit, and one may be selected (a click on it, or {@link #select}). Its items may change while the
 * screen is open: they are read every frame.
 */
public final class ScrollList<T> extends Widget {

    /** The scroll bar's width; a list keeps room for it, so its columns do not move when it shows. */
    public static final int BAR = 6;

    private final Supplier<List<T>> items;
    private final int rowHeight;
    private final RowBuilder<T> row;
    private int scroll;
    private Function<T, Boolean> selected = item -> false;
    private java.util.function.Consumer<T> onPick = item -> { };
    private boolean dragging;

    /** Builds the widget of a row: the item and whether it is the selected one. */
    @FunctionalInterface
    public interface RowBuilder<T> {
        Widget build(T item, int index);
    }

    ScrollList(Ui ui, Supplier<List<T>> items, int rowHeight, RowBuilder<T> row) {
        super(ui);
        this.items = items;
        this.rowHeight = Math.max(1, rowHeight);
        this.row = row;
        padding(ui.theme().inside(Frame.INSET));
    }

    /** Which item is the selected one, lit. */
    public ScrollList<T> selected(Function<T, Boolean> which) {
        selected = which;
        return this;
    }

    /** Called with the item a row stands for when it is clicked. */
    public ScrollList<T> onPick(java.util.function.Consumer<T> picked) {
        onPick = picked;
        return this;
    }

    @Override
    protected boolean laysOutChildren() {
        return false;
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(40, rowHeight * 3);
    }

    public int scroll() {
        return scroll;
    }

    /** How far down it can scroll, in pixels: none while every row is in sight. */
    public int maxScroll() {
        return Math.max(0, items.get().size() * rowHeight - inside().height());
    }

    private Rect inside() {
        var box = bounds().inset(padding());
        return new Rect(box.x(), box.y(), box.width() - BAR - 1, box.height());
    }

    public void scrollTo(int pixels) {
        scroll = Math.max(0, Math.min(maxScroll(), pixels));
    }

    /** Scrolls the least so the item at {@code index} is in sight. */
    public void reveal(int index) {
        int top = index * rowHeight;
        if (top < scroll) {
            scrollTo(top);
        } else if (top + rowHeight > scroll + inside().height()) {
            scrollTo(top + rowHeight - inside().height());
        }
    }

    /** The index of the item under the point, if a row is there. */
    public java.util.OptionalInt rowAt(double x, double y) {
        var inside = inside();
        if (!inside.contains(x, y)) {
            return java.util.OptionalInt.empty();
        }
        int index = (int) ((y - inside.y() + scroll) / rowHeight);
        return index < items.get().size() ? java.util.OptionalInt.of(index) : java.util.OptionalInt.empty();
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        canvas.frame(Frame.INSET, bounds());
        scrollTo(scroll);
        var list = items.get();
        var inside = inside();
        canvas.clip(inside);
        int first = scroll / rowHeight;
        int last = Math.min(list.size(), (scroll + inside.height()) / rowHeight + 1);
        for (int i = first; i < last; i++) {
            var box = new Rect(inside.x(), inside.y() + i * rowHeight - scroll, inside.width(), rowHeight);
            var item = list.get(i);
            if (Boolean.TRUE.equals(selected.apply(item))) {
                canvas.fill(box, ui.theme().selection());
            } else if (box.contains(pointer.x(), pointer.y()) && inside.contains(pointer.x(), pointer.y())) {
                canvas.fill(box, ui.theme().hover());
            }
            var widget = row.build(item, i);
            Layout.solve(widget, box);
            widget.draw(canvas, pointer);
        }
        canvas.unclip();
        int max = maxScroll();
        if (max > 0) {
            var track = track();
            canvas.frame(Frame.TRACK, track);
            canvas.frame(Frame.THUMB, thumb(track, max));
        }
    }

    private Rect track() {
        var box = bounds().inset(padding());
        return new Rect(box.right() - BAR, box.y(), BAR, box.height());
    }

    private Rect thumb(Rect track, int max) {
        int total = items.get().size() * rowHeight;
        int height = Math.max(8, track.height() * track.height() / Math.max(1, total));
        int top = track.y() + (track.height() - height) * scroll / max;
        return new Rect(track.x(), top, BAR, height);
    }

    @Override
    public boolean scroll(double x, double y, double amount) {
        if (maxScroll() == 0) {
            return false;
        }
        scrollTo(scroll - (int) Math.round(amount * rowHeight));
        return true;
    }

    @Override
    public boolean click(double x, double y, int button) {
        if (button != 0) {
            return false;
        }
        if (maxScroll() > 0 && track().contains(x, y)) {
            dragging = true;
            drag(x, y, 0, 0);
            return true;
        }
        var at = rowAt(x, y);
        if (at.isEmpty()) {
            return false;
        }
        var widget = row.build(items.get().get(at.getAsInt()), at.getAsInt());
        var inside = inside();
        Layout.solve(widget, new Rect(inside.x(), inside.y() + at.getAsInt() * rowHeight - scroll, inside.width(), rowHeight));
        // A button in the row answers before the row.
        for (var node : Layout.path(widget, x, y).reversed()) {
            if (node instanceof Widget inner && inner != widget && inner.click(x, y, button)) {
                return true;
            }
        }
        ui.clickSound().run();
        onPick.accept(items.get().get(at.getAsInt()));
        return true;
    }

    /** The pointer moved with its button held; whether this list's thumb is being dragged. */
    @Override
    public boolean drag(double x, double y, double dx, double dy) {
        if (!dragging) {
            return false;
        }
        var track = track();
        int max = maxScroll();
        var thumb = thumb(track, max);
        int room = Math.max(1, track.height() - thumb.height());
        scrollTo((int) Math.round((y - track.y() - thumb.height() / 2.0) * max / room));
        return true;
    }

    @Override
    public void release() {
        dragging = false;
    }

    /** IntSupplier of the row height, for rows that size themselves to it. */
    public IntSupplier rowHeight() {
        return () -> rowHeight;
    }
}
