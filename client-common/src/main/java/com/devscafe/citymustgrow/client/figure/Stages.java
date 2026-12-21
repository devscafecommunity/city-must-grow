package com.devscafe.citymustgrow.client.figure;

import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Figure;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/**
 * The stage the screens show someone whole on (decision ui-kit §figuras), as Mount &amp; Blade's
 * party screen does: the figure in the dark, their name and what they are written over its top in
 * light letters, and a hint to turn them under their feet.
 */
public final class Stages {

    /** The least a stage is: wide enough for a rider, tall enough for a person. */
    public static final int MIN_WIDTH = 96;
    public static final int MIN_HEIGHT = 120;
    /** How far the words keep from the stage's rim. */
    private static final int INSET = 5;
    /** Lines of words over the figure: the name, and what they are. */
    private static final int CAPTION_LINES = 2;

    private Stages() {
    }

    /** A stage of {@code model}, captioned {@code name} and, under it, {@code what}; it fills the room it is given. */
    public static Widget of(Ui ui, Supplier<Optional<Figure.Model>> model, Supplier<Component> name, Supplier<Component> what) {
        return of(ui, model, name, what, List::of);
    }

    /** The same, with {@code notes} on it shown by the pointer (what a soldier was told), over the hint to turn them. */
    public static Widget of(Ui ui, Supplier<Optional<Figure.Model>> model, Supplier<Component> name, Supplier<Component> what,
                            Supplier<List<Component>> notes) {
        Figure figure = ui.figure(model, MIN_WIDTH, MIN_HEIGHT).headroom(INSET + CAPTION_LINES * ui.lineHeight())
                .tooltipLines(() -> {
                    var lines = new ArrayList<Component>(notes.get());
                    lines.add(Component.translatable("citymustgrow.figure.turn"));
                    return lines;
                });
        figure.grow();
        var caption = ui.column(ui.text(name, Tone.ON_WOOD).centered().width(Sizing.fill()),
                        ui.text(what, Tone.ON_WOOD).centered().width(Sizing.fill()))
                .gap(0).padding(INSET).width(Sizing.fill());
        return ui.stack(figure, caption).grow();
    }
}
