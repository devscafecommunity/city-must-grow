package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;

/** An item, as the inventory shows it: sixteen pixels a side. */
public final class ItemIcon extends Widget {

    public static final int SIZE = 16;

    private final Supplier<ItemStack> stack;

    ItemIcon(Ui ui, Supplier<ItemStack> stack) {
        super(ui);
        this.stack = stack;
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
            canvas.item(found, box.x() + (box.width() - SIZE) / 2, box.y() + (box.height() - SIZE) / 2);
        }
    }
}
