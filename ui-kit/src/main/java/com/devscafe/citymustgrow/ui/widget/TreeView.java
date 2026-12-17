package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * A tree of nodes on a ruled board, as the game shows its advancements: the nodes stand in
 * columns (a stage each, its title over it, the columns linked one to the next along the top), and
 * a node that grows out of another is linked to it by a line, on the other's row where it can be.
 * Each node is its icon on a tile: gold-rimmed once done, bleached while locked. The board is
 * dragged to look round it, or turned with the wheel; hovering a node shows what it says.
 *
 * <p>Where each node goes is worked out once, from the columns and the links alone ({@link #place}):
 * the chains first, each on a row of its own all along its length so no line runs through another
 * node, then the nodes on their own in the rows left in their column.
 */
public final class TreeView extends Widget {

    /** How far a node has come. */
    public enum State { DONE, OPEN, LOCKED }

    /** A stage: its title, in two lines, and whether it is reached. */
    public record Column(Component title, Component subtitle, boolean reached) {
    }

    /**
     * A node: its own id, its column, the id of the node it grows out of (if that is in the tree),
     * its icon, how far it has come, a word over its icon's corner (how many stand) and what hovering
     * it shows.
     */
    public record Entry(String id, int column, Optional<String> parent, Supplier<ItemStack> icon, State state,
                        Optional<String> count, List<Component> tooltip) {

        public Entry {
            Objects.requireNonNull(id, "id");
            tooltip = List.copyOf(tooltip);
        }
    }

    /** Where a node stands on the board: its column and its row. */
    record Spot(int column, int row) {
    }

    public static final int NODE = 24;
    static final int COLUMN = 72;
    static final int ROW = 32;
    /** The band of titles over the columns. */
    static final int HEADER = 28;
    static final int MARGIN = 8;

    private final List<Column> columns;
    private final List<Entry> entries;
    private final Map<String, Spot> spots;
    private double panX;
    private double panY;
    private boolean dragging;

    TreeView(Ui ui, List<Column> columns, List<Entry> entries) {
        super(ui);
        this.columns = List.copyOf(columns);
        this.entries = List.copyOf(entries);
        this.spots = place(this.columns.size(), this.entries);
        padding(ui.theme().inside(Frame.INSET));
    }

    /**
     * The spot of every node. Chains (a node and those that grow out of it) are laid first, each
     * link on its parent's row and that row kept for it in every column it crosses; a node with two
     * children sends the second to a row of its own. Then every node on its own takes the first row
     * free in its column.
     */
    static Map<String, Spot> place(int columnCount, List<Entry> entries) {
        var byId = new LinkedHashMap<String, Entry>();
        entries.forEach(entry -> byId.put(entry.id(), entry));
        var children = new TreeMap<String, List<Entry>>();
        for (var entry : entries) {
            entry.parent().filter(byId::containsKey)
                    .ifPresent(parent -> children.computeIfAbsent(parent, id -> new ArrayList<>()).add(entry));
        }
        var taken = new ArrayList<java.util.Set<Integer>>();
        for (int i = 0; i < Math.max(1, columnCount); i++) {
            taken.add(new java.util.TreeSet<>());
        }
        var spots = new LinkedHashMap<String, Spot>();
        for (var entry : entries) {
            boolean root = entry.parent().filter(byId::containsKey).isEmpty();
            if (root && children.containsKey(entry.id())) {
                int column = clampColumn(taken, entry.column());
                chain(entry, freeRow(taken, column, column), children, taken, spots);
            }
        }
        for (var entry : entries) {
            if (!spots.containsKey(entry.id())) {
                int column = clampColumn(taken, entry.column());
                int row = freeRow(taken, column, column);
                taken.get(column).add(row);
                spots.put(entry.id(), new Spot(column, row));
            }
        }
        return spots;
    }

    private static void chain(Entry entry, int row, Map<String, List<Entry>> children, List<java.util.Set<Integer>> taken,
                              Map<String, Spot> spots) {
        int column = clampColumn(taken, entry.column());
        taken.get(column).add(row);
        spots.put(entry.id(), new Spot(column, row));
        boolean first = true;
        for (var child : children.getOrDefault(entry.id(), List.of())) {
            int to = clampColumn(taken, child.column());
            int from = Math.min(column + 1, to);
            int childRow = first && rowFree(taken, from, to, row) ? row : freeRow(taken, from, to);
            // The line keeps to its row through every column it crosses.
            for (int c = from; c < to; c++) {
                taken.get(c).add(childRow);
            }
            first = false;
            chain(child, childRow, children, taken, spots);
        }
    }

    private static int clampColumn(List<java.util.Set<Integer>> taken, int column) {
        return Math.clamp(column, 0, taken.size() - 1);
    }

    private static boolean rowFree(List<java.util.Set<Integer>> taken, int from, int to, int row) {
        for (int c = from; c <= to; c++) {
            if (taken.get(c).contains(row)) {
                return false;
            }
        }
        return true;
    }

    /** The first row free in every column from {@code from} to {@code to}. */
    private static int freeRow(List<java.util.Set<Integer>> taken, int from, int to) {
        int row = 0;
        while (!rowFree(taken, from, to, row)) {
            row++;
        }
        return row;
    }

    /** Where a node's spot is on the board, before panning. */
    Spot spot(String id) {
        return spots.get(id);
    }

    @Override
    protected Size content(int maxWidth) {
        return new Size(COLUMN * 2, HEADER + ROW * 3);
    }

    /** How wide and tall the whole board is. */
    int boardWidth() {
        return MARGIN * 2 + COLUMN * Math.max(1, columns.size());
    }

    int boardHeight() {
        int rows = spots.values().stream().mapToInt(Spot::row).max().orElse(0) + 1;
        return HEADER + MARGIN + rows * ROW;
    }

    private Rect view() {
        return bounds().inset(padding());
    }

    private double maxPanX() {
        return Math.max(0, boardWidth() - view().width());
    }

    private double maxPanY() {
        return Math.max(0, boardHeight() - view().height());
    }

    /** Pans so the column is in sight, as near the left as the board allows. */
    public TreeView focus(int column) {
        panX = Math.max(0, COLUMN * (column - 1));
        return this;
    }

    private void clampPan() {
        panX = Math.clamp(panX, 0, maxPanX());
        panY = Math.clamp(panY, 0, maxPanY());
    }

    private int originX() {
        return view().x() + MARGIN - (int) Math.round(panX);
    }

    private int originY() {
        return view().y() - (int) Math.round(panY);
    }

    private Rect nodeBox(Spot spot) {
        int x = originX() + spot.column() * COLUMN + (COLUMN - NODE) / 2;
        int y = originY() + HEADER + MARGIN / 2 + spot.row() * ROW;
        return new Rect(x, y, NODE, NODE);
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        clampPan();
        var view = view();
        canvas.frame(Frame.INSET, bounds());
        canvas.clip(view);
        canvas.frame(Frame.BOARD, new Rect(view.x() - (int) Math.round(panX) % 8 - 8, view.y() - (int) Math.round(panY) % 8 - 8,
                view.width() + 16, view.height() + 16));
        int ink = ui.theme().color(Tone.INK);
        int faint = ui.theme().color(Tone.MUTED);
        // The titles, the columns linked along the top.
        for (int c = 0; c < columns.size(); c++) {
            var column = columns.get(c);
            int left = originX() + c * COLUMN;
            if (c > 0) {
                int y = originY() + HEADER / 2;
                canvas.line(left - 6, y, left + 4, y, column.reached() ? ink : faint);
            }
            var tone = column.reached() ? Tone.TITLE : Tone.MUTED;
            title(canvas, column.title(), left, originY() + 4, tone);
            title(canvas, column.subtitle(), left, originY() + 4 + ui.lineHeight(), column.reached() ? Tone.INK : Tone.MUTED);
        }
        // The links, under the nodes.
        for (var entry : entries) {
            var parent = entry.parent().map(spots::get);
            if (parent.isEmpty()) {
                continue;
            }
            var from = nodeBox(parent.get());
            var to = nodeBox(spots.get(entry.id()));
            int color = entry.state() == State.LOCKED ? faint : ink;
            int y0 = from.y() + NODE / 2;
            int y1 = to.y() + NODE / 2;
            int bend = to.x() - (COLUMN - NODE) / 2;
            canvas.line(from.right(), y0, bend, y0, color);
            canvas.line(bend, y0, bend, y1, color);
            canvas.line(bend, y1, to.x() - 1, y1, color);
        }
        Entry hovered = null;
        for (var entry : entries) {
            var box = nodeBox(spots.get(entry.id()));
            var frame = switch (entry.state()) {
                case DONE -> Frame.NODE_DONE;
                case OPEN -> Frame.NODE;
                case LOCKED -> Frame.NODE_LOCKED;
            };
            canvas.frame(frame, box);
            boolean on = view.contains(pointer.x(), pointer.y()) && box.contains(pointer.x(), pointer.y());
            if (on) {
                canvas.fill(box.inset(com.devscafe.citymustgrow.ui.layout.Insets.all(3)), ui.theme().hover());
                hovered = entry;
            }
            var stack = entry.icon().get();
            if (stack != null && !stack.isEmpty()) {
                int x = box.x() + (NODE - ItemIcon.SIZE) / 2;
                int y = box.y() + (NODE - ItemIcon.SIZE) / 2;
                if (entry.count().isPresent()) {
                    canvas.itemCount(stack, x, y, entry.count().get());
                } else {
                    canvas.item(stack, x, y);
                }
            }
        }
        canvas.unclip();
        if (hovered != null && !dragging && !hovered.tooltip().isEmpty()) {
            canvas.tooltip(hovered.tooltip(), (int) pointer.x(), (int) pointer.y());
        }
    }

    /** A column's title, cut to the column and centred on it. */
    private void title(Canvas canvas, Component text, int left, int y, Tone tone) {
        var line = text.getVisualOrderText();
        int room = COLUMN - 4;
        int width = ui.font().width(line);
        if (width > room) {
            var cut = ui.font().plainSubstrByWidth(text.getString(), room - ui.font().width(Text.ELLIPSIS)) + Text.ELLIPSIS;
            line = Component.literal(cut).getVisualOrderText();
            width = ui.font().width(line);
        }
        canvas.text(line, left + (COLUMN - width) / 2, y, tone);
    }

    @Override
    public boolean click(double x, double y, int button) {
        if (button != 0 || !view().contains(x, y)) {
            return false;
        }
        dragging = true;
        return true;
    }

    @Override
    public boolean drag(double x, double y, double dx, double dy) {
        if (!dragging) {
            return false;
        }
        panX -= dx;
        panY -= dy;
        clampPan();
        return true;
    }

    @Override
    public void release() {
        dragging = false;
    }

    @Override
    public boolean scroll(double x, double y, double amount) {
        if (maxPanY() > 0) {
            panY -= amount * ROW / 2.0;
        } else {
            panX -= amount * COLUMN / 2.0;
        }
        clampPan();
        return true;
    }
}
