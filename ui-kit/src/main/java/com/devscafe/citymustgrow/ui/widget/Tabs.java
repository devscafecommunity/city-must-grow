package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Axis;
import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.network.chat.Component;

/**
 * Tabs on wood: the chosen one is paper, the others wood; a click chooses. Too many for one row,
 * they wrap onto more, each row as wide as the widget.
 */
public final class Tabs extends Widget {

    private final List<Component> names;
    private final IntSupplier chosen;
    private final IntConsumer choose;

    Tabs(Ui ui, List<Component> names, IntSupplier chosen, IntConsumer choose) {
        super(ui);
        this.names = List.copyOf(names);
        this.chosen = chosen;
        this.choose = choose;
        axis(Axis.ROW);
        minSize(0, Button.HEIGHT);
    }

    @Override
    protected Size content(int maxWidth) {
        var rows = rows(maxWidth);
        int widest = rows.stream().mapToInt(row -> row.stream().mapToInt(this::tabWidth).sum()).max().orElse(0);
        return new Size(widest, rows.size() * Button.HEIGHT);
    }

    private int tabWidth(int index) {
        return tabWidth(names.get(index));
    }

    private int tabWidth(Component name) {
        return ui.font().width(name) + ui.theme().inside(Frame.BUTTON).horizontal() + 4;
    }

    /** The tabs packed into rows no wider than {@code width}, in order; each row holds one at least. */
    private List<List<Integer>> rows(int width) {
        var rows = new java.util.ArrayList<List<Integer>>();
        var row = new java.util.ArrayList<Integer>();
        int used = 0;
        for (int i = 0; i < names.size(); i++) {
            int w = tabWidth(i);
            if (!row.isEmpty() && used + w > width) {
                rows.add(row);
                row = new java.util.ArrayList<>();
                used = 0;
            }
            row.add(i);
            used += w;
        }
        if (!row.isEmpty()) {
            rows.add(row);
        }
        return rows;
    }

    /** The box of each tab: rows as wide as this widget, the room left shared among a row's tabs. */
    List<Rect> tabs() {
        var box = bounds();
        var boxes = new Rect[names.size()];
        var rows = rows(box.width());
        int y = box.y();
        for (var row : rows) {
            int natural = row.stream().mapToInt(this::tabWidth).sum();
            int spare = Math.max(0, box.width() - natural);
            int x = box.x();
            for (int k = 0; k < row.size(); k++) {
                int index = row.get(k);
                int extra = spare * (k + 1) / row.size() - spare * k / row.size();
                int width = Math.min(tabWidth(index) + extra, Math.max(0, box.right() - x));
                boxes[index] = new Rect(x, y, width, Button.HEIGHT);
                x += width;
            }
            y += Button.HEIGHT;
        }
        return java.util.Arrays.asList(boxes);
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        var boxes = tabs();
        for (int i = 0; i < names.size(); i++) {
            var tab = boxes.get(i);
            boolean on = i == chosen.getAsInt();
            boolean hover = tab.contains(pointer.x(), pointer.y());
            canvas.frame(on ? Frame.PAPER : hover ? Frame.BUTTON_HOVER : Frame.BUTTON, tab);
            var name = names.get(i);
            canvas.text(name, tab.x() + (tab.width() - ui.font().width(name)) / 2, tab.y() + (tab.height() - ui.lineHeight() + 2) / 2,
                    on ? Tone.TITLE : Tone.ON_WOOD);
        }
    }

    @Override
    public boolean click(double x, double y, int button) {
        var boxes = tabs();
        for (int i = 0; i < boxes.size(); i++) {
            if (button == 0 && boxes.get(i).contains(x, y) && i != chosen.getAsInt()) {
                ui.clickSound().run();
                choose.accept(i);
                return true;
            }
        }
        return false;
    }
}
