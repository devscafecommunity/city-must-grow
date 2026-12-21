package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Axis;
import com.devscafe.citymustgrow.ui.layout.Node;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Theme;
import com.devscafe.citymustgrow.ui.theme.Tone;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Where a kit screen gets its widgets: each made in the theme, spaced by its steps, so two screens
 * built from it look of a piece. A screen says what it shows and how it is arranged, never a colour
 * or a texture.
 *
 * <pre>{@code
 * ui.window(ui.header(title),
 *         ui.row(ui.text(name).grow(), ui.badge(state, Tone.GOOD)),
 *         ui.list(() -> people, 12, (person, i) -> ui.row(ui.text(person.name()))),
 *         ui.footer(ui.button(done, this::onClose)))
 * }</pre>
 */
public final class Ui {

    private final Theme theme;
    private final Font font;
    private final Runnable clickSound;
    private boolean shift;

    public Ui(Theme theme, Font font, Runnable clickSound) {
        this.theme = theme;
        this.font = font;
        this.clickSound = clickSound;
    }

    public Theme theme() {
        return theme;
    }

    public Font font() {
        return font;
    }

    /** A line of text, and the space under it. */
    public int lineHeight() {
        return font.lineHeight + 1;
    }

    Runnable clickSound() {
        return clickSound;
    }

    /** Whether shift was held at the last click: a button may do more with it (sell all, buy many). */
    public boolean shiftHeld() {
        return shift;
    }

    void shift(boolean held) {
        shift = held;
    }

    // Boxes.

    /** Children one under another, a small step apart. */
    public Box column(Node... children) {
        return new Box(this, Optional.empty()).axis(Axis.COLUMN).gap(theme.spacing().small()).add(children);
    }

    /** Children side by side, a small step apart, centered across. */
    public Box row(Node... children) {
        return new Box(this, Optional.empty()).axis(Axis.ROW).gap(theme.spacing().small())
                .alignAcross(Align.CENTER).add(children);
    }

    /** Children on top of one another, on the same place. */
    public Box stack(Node... children) {
        return new Box(this, Optional.empty()).axis(Axis.STACK).add(children);
    }

    /** A column on a frame of the theme, kept inside its border. */
    public Box framed(Frame frame, Node... children) {
        return new Box(this, Optional.of(frame)).axis(Axis.COLUMN).gap(theme.spacing().small()).add(children);
    }

    /** A screen's window: a wooden frame round parchment, its sections a medium step apart. */
    public Box window(Node... children) {
        return framed(Frame.WINDOW, children).gap(theme.spacing().medium());
    }

    /** A section on its sheet of paper, its title over it. */
    public Box section(Component title, Node... children) {
        var box = framed(Frame.PAPER, heading(title));
        return box.add(children);
    }

    /** Room that takes what its row or column has left: pushes what follows to the end. */
    public Box spacer() {
        return new Box(this, Optional.empty()).grow();
    }

    /** A gap of a fixed size, on both sides. */
    public Box gap(int pixels) {
        return new Box(this, Optional.empty()).size(pixels, pixels);
    }

    // Text.

    public Text text(Component line) {
        return text(() -> line, Tone.INK);
    }

    public Text text(Component line, Tone tone) {
        return text(() -> line, tone);
    }

    /** Text that may change while the screen is open. */
    public Text text(Supplier<Component> line, Tone tone) {
        return new Text(this, line, tone);
    }

    /** Text that wraps to its box. */
    public Text paragraph(Component text) {
        return text(text).wrap();
    }

    public Text muted(Component line) {
        return text(line, Tone.MUTED);
    }

    /** A section's title. */
    public Text heading(Component title) {
        return text(title, Tone.TITLE);
    }

    /** A screen's title, on a wooden plate across the window. */
    public Box header(Component title) {
        return framed(Frame.PLANK, text(title, Tone.ON_WOOD).centered()).width(Sizing.fill());
    }

    /** A label and its value on one line, the value at the end. */
    public Box field(Component label, Supplier<Component> value, Supplier<Tone> tone) {
        return row(muted(label), spacer().height(Sizing.fixed(1)), text(value, Tone.INK).tone(tone)).width(Sizing.fill());
    }

    public Rule rule() {
        return new Rule(this).width(Sizing.fill());
    }

    // Controls.

    public Button button(Component label, Runnable press) {
        return new Button(this, () -> label, press);
    }

    /** A button whose label may change while the screen is open. */
    public Button button(Supplier<Component> label, Runnable press) {
        return new Button(this, label, press);
    }

    public Check check(Component label, BooleanSupplier on, Consumer<Boolean> set) {
        return new Check(this, label, on, set);
    }

    public Tabs tabs(List<Component> names, IntSupplier chosen, IntConsumer choose) {
        return new Tabs(this, names, chosen, choose);
    }

    public TextField input(Component hint, String value, Consumer<String> changed) {
        return new TextField(this, hint, value, changed);
    }

    /** The buttons at the bottom of a window, at its end. */
    public Box footer(Node... buttons) {
        var row = row(spacer().height(Sizing.fixed(1))).width(Sizing.fill());
        return row.add(buttons);
    }

    // Showing.

    public Gauge gauge(DoubleSupplier value, Supplier<Tone> tone) {
        return new Gauge(this, value, tone);
    }

    public Badge badge(Component text, Tone tone) {
        return new Badge(this, text, tone);
    }

    public ItemIcon item(Supplier<ItemStack> stack) {
        return new ItemIcon(this, stack);
    }

    /** Someone's face, {@code size} pixels a side, from their skin; nothing when there is none. */
    public Portrait portrait(Supplier<java.util.Optional<net.minecraft.resources.Identifier>> skin, int size) {
        return new Portrait(this, skin, size);
    }

    /**
     * Someone whole, in 3D, on a stage at least {@code width} by {@code height} pixels: see
     * {@link Figure}; an empty stage when there is no one.
     */
    public Figure figure(Supplier<Optional<Figure.Model>> model, int width, int height) {
        return new Figure(this, model, width, height);
    }

    public ItemIcon item(ItemStack stack) {
        return new ItemIcon(this, () -> stack);
    }

    /** A tree of nodes in columns on a board that pans, as the game shows its advancements: see {@link TreeView}. */
    public TreeView tree(List<TreeView.Column> columns, List<TreeView.Entry> entries) {
        return new TreeView(this, columns, entries);
    }

    /** Rows of a list, only those in sight built: see {@link ScrollList}. */
    public <T> ScrollList<T> list(Supplier<List<T>> items, int rowHeight, ScrollList.RowBuilder<T> row) {
        return new ScrollList<>(this, items, rowHeight, row);
    }

    /**
     * The headers over a list's columns: laid like a {@link #listRow} in the list, so each header
     * stands over its column. Give its cells the widths of the rows' cells.
     */
    public Box listHeader(Node... cells) {
        var row = row(cells);
        var inset = theme.inside(Frame.INSET);
        return row.padding(new com.devscafe.citymustgrow.ui.layout.Insets(0, inset.right() + theme.spacing().small()
                + ScrollList.BAR + 1, 0, inset.left() + theme.spacing().small())).width(Sizing.fill());
    }

    /** A row of a list: its cells side by side, a small step in from its ends. */
    public Box listRow(Node... cells) {
        var row = row(cells);
        return row.padding(com.devscafe.citymustgrow.ui.layout.Insets.of(0, theme.spacing().small()));
    }
}
