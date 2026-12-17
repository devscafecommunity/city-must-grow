package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;

/** An item, as the inventory shows it: sixteen pixels a side. */
public final class ItemIcon extends Widget {

    public static final int SIZE = 16;

    private final Supplier<ItemStack> stack;
    private Supplier<String> count = () -> null;

    ItemIcon(Ui ui, Supplier<ItemStack> stack) {
        super(ui);
        this.stack = stack;
    }

    /** A word over its corner, as the inventory writes a stack's count ("64", "1.2k"). */
    public ItemIcon count(Supplier<String> written) {
        count = written;
        return this;
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(SIZE, SIZE);
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        var found = stack.get();
        if (found != null && !found.isEmpty()) {
            var box = bounds();
            int x = box.x() + (box.width() - SIZE) / 2;
            int y = box.y() + (box.height() - SIZE) / 2;
            var written = count.get();
            if (written == null) {
                canvas.item(found, x, y);
            } else {
                canvas.itemCount(found, x, y, written);
            }
        }
    }
}
