package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;

/**
 * Someone's face, as their skin draws it (the head and its hat layer), {@code size} pixels a side,
 * in a sunken frame; nothing where there is no skin (a golem).
 */
public final class Portrait extends Widget {

    private final Supplier<Optional<Identifier>> skin;
    private final int size;

    Portrait(Ui ui, Supplier<Optional<Identifier>> skin, int size) {
        super(ui);
        this.skin = skin;
        this.size = size;
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(size, size);
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        var box = bounds();
        skin.get().ifPresent(found -> canvas.face(found, box.x() + (box.width() - size) / 2, box.y() + (box.height() - size) / 2, size));
    }
}
