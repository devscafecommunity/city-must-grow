package com.devscafe.citymustgrow.ui.gallery;

import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Every widget of the kit on one screen, in its theme, for a look at them together: what a new
 * screen is built from, on two tabs. Opened by the client game test (a screenshot of each tab).
 */
public final class GalleryScreen extends KitScreen {

    private int tab;
    private boolean ticked = true;
    private int presses;

    public GalleryScreen() {
        this(0);
    }

    /** Opened on a tab: 0 the widgets, 1 what shows a state. */
    public GalleryScreen(int tab) {
        super(Component.literal("UI kit"));
        this.tab = tab;
    }

    @Override
    protected int maxWidth() {
        return 380;
    }

    @Override
    protected int maxHeight() {
        return 260;
    }

    @Override
    protected Widget build(Ui ui) {
        var text = ui.section(Component.literal("Text"),
                ui.text(Component.literal("Ink: plain reading")),
                ui.muted(Component.literal("Muted: hints and headers")),
                ui.row(ui.text(Component.literal("Good"), Tone.GOOD), ui.text(Component.literal("Alarm"), Tone.ALARM),
                        ui.text(Component.literal("Accent"), Tone.ACCENT)),
                ui.paragraph(Component.literal("A paragraph wraps to its box, however wide the window is, and a line "
                        + "too long for its box is cut with an ellipsis.")).width(Sizing.fill()),
                ui.rule(),
                ui.field(Component.literal("Field"), () -> Component.literal(presses + " presses"), () -> Tone.INK))
                .width(Sizing.fill(3)).height(Sizing.fill());
        var controls = ui.section(Component.literal("Controls"),
                ui.button(() -> Component.literal("Press (" + presses + ")"), () -> presses++).width(Sizing.fill()),
                ui.button(Component.literal("Disabled"), () -> { }).enabled(() -> false).width(Sizing.fill()),
                ui.check(Component.literal("A box to tick"), () -> ticked, on -> ticked = on),
                ui.input(Component.literal("Type here"), "", typed -> { }).width(Sizing.fill()))
                .width(Sizing.fill(2)).height(Sizing.fill());
        var showing = ui.section(Component.literal("Showing"),
                ui.row(ui.badge(Component.literal("calm"), Tone.GOOD), ui.badge(Component.literal("alarm"), Tone.ALARM),
                        ui.badge(Component.literal("3 new"), Tone.ACCENT)),
                ui.row(ui.item(new ItemStack(Items.IRON_SWORD)), ui.item(new ItemStack(Items.BREAD)),
                        ui.item(new ItemStack(Items.EMERALD)), ui.item(new ItemStack(Items.OAK_LOG))),
                ui.field(Component.literal("Readiness"), () -> Component.literal("70%"), () -> Tone.GOOD),
                ui.gauge(() -> 0.7, () -> Tone.GOOD).width(Sizing.fill()),
                ui.field(Component.literal("Health"), () -> Component.literal("25%"), () -> Tone.ALARM),
                ui.gauge(() -> 0.25, () -> Tone.ALARM).width(Sizing.fill()),
                ui.field(Component.literal("Stock"), () -> Component.literal("50%"), () -> Tone.ACCENT),
                ui.gauge(() -> 0.5, () -> Tone.ACCENT).width(Sizing.fill()))
                .width(Sizing.fill()).height(Sizing.fill());
        List<Integer> rows = IntStream.rangeClosed(1, 40).boxed().toList();
        var list = ui.framed(Frame.PAPER, ui.heading(Component.literal("A list of 40")),
                ui.list(() -> rows, 12, (n, i) -> ui.listRow(ui.text(Component.literal("Row " + n)).width(Sizing.fill()),
                        ui.muted(Component.literal(n % 3 == 0 ? "third" : "")))).grow())
                .width(Sizing.fill(2)).height(Sizing.fill());
        return ui.window(ui.header(title),
                ui.tabs(List.of(Component.literal("Widgets"), Component.literal("Showing")), () -> tab, chosen -> {
                    tab = chosen;
                    rebuild();
                }),
                tab == 0 ? ui.row(text, controls, list).grow() : ui.row(showing, list).grow(),
                ui.footer(ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64))));
    }
}
