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

/** A row of tabs on a plank: the chosen one is paper, the others wood; a click chooses. */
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
        int width = 0;
        for (var name : names) {
            width += tabWidth(name);
        }
        return new Size(width, Button.HEIGHT);
    }

    private int tabWidth(Component name) {
        return ui.font().width(name) + ui.theme().inside(Frame.BUTTON).horizontal() + 4;
    }

    /** The box of each tab, laid along this widget. */
    List<Rect> tabs() {
        var box = bounds();
        var boxes = new java.util.ArrayList<Rect>();
        int x = box.x();
        for (var name : names) {
            int width = Math.min(tabWidth(name), Math.max(0, box.right() - x));
            boxes.add(new Rect(x, box.y(), width, box.height()));
            x += width;
        }
        return boxes;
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
