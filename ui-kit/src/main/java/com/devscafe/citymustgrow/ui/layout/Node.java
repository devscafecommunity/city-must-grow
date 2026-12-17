package com.devscafe.citymustgrow.ui.layout;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A box of a laid-out tree: how it is sized ({@link Sizing}) on each side, the room it keeps inside
 * its edges, and how it lays its children ({@link Axis}, a gap between them, where they sit). A leaf
 * says how big its content is ({@link #content}); {@link Layout} gives every box its place
 * ({@link #bounds}).
 */
public abstract class Node {

    private Sizing width = Sizing.FIT;
    private Sizing height = Sizing.FIT;
    private Insets padding = Insets.NONE;
    private Axis axis = Axis.COLUMN;
    private int gap;
    private Align across = Align.STRETCH;
    private Align along = Align.START;
    private int minWidth;
    private int minHeight;
    private final List<Node> children = new ArrayList<>();
    private Rect bounds = Rect.EMPTY;

    /**
     * How big the content of this box is (not its padding) given the width it may take: a text
     * wraps to it. A box with children is as big as they are; a leaf says.
     */
    protected Size content(int maxWidth) {
        return Size.ZERO;
    }

    /** Whether the layout lays out this box's children (a list lays out its own rows). */
    protected boolean laysOutChildren() {
        return true;
    }

    public List<Node> children() {
        return children;
    }

    @SuppressWarnings("unchecked")
    private <T extends Node> T self() {
        return (T) this;
    }

    public <T extends Node> T add(Node... more) {
        for (var child : more) {
            children.add(Objects.requireNonNull(child, "child"));
        }
        return self();
    }

    public <T extends Node> T addAll(List<? extends Node> more) {
        more.forEach(child -> children.add(Objects.requireNonNull(child, "child")));
        return self();
    }

    public <T extends Node> T width(Sizing sizing) {
        width = Objects.requireNonNull(sizing, "sizing");
        return self();
    }

    public <T extends Node> T height(Sizing sizing) {
        height = Objects.requireNonNull(sizing, "sizing");
        return self();
    }

    public <T extends Node> T size(int w, int h) {
        width = Sizing.fixed(w);
        height = Sizing.fixed(h);
        return self();
    }

    /** Fills the room its parent has left, on both sides. */
    public <T extends Node> T grow() {
        width = Sizing.fill();
        height = Sizing.fill();
        return self();
    }

    public <T extends Node> T padding(Insets insets) {
        padding = Objects.requireNonNull(insets, "insets");
        return self();
    }

    public <T extends Node> T padding(int each) {
        return padding(Insets.all(each));
    }

    public <T extends Node> T axis(Axis lay) {
        axis = Objects.requireNonNull(lay, "lay");
        return self();
    }

    public <T extends Node> T gap(int pixels) {
        gap = Math.max(0, pixels);
        return self();
    }

    /** Where the children sit across the axis. */
    public <T extends Node> T alignAcross(Align align) {
        across = Objects.requireNonNull(align, "align");
        return self();
    }

    /** Where the children sit along the axis when there is room left. */
    public <T extends Node> T alignAlong(Align align) {
        along = Objects.requireNonNull(align, "align");
        return self();
    }

    public <T extends Node> T minSize(int w, int h) {
        minWidth = Math.max(0, w);
        minHeight = Math.max(0, h);
        return self();
    }

    public Sizing width() {
        return width;
    }

    public Sizing height() {
        return height;
    }

    public Insets padding() {
        return padding;
    }

    public Axis axis() {
        return axis;
    }

    public int gap() {
        return gap;
    }

    public Align across() {
        return across;
    }

    public Align along() {
        return along;
    }

    public int minWidth() {
        return minWidth;
    }

    public int minHeight() {
        return minHeight;
    }

    /** Where the layout put this box; empty before it was laid out. */
    public Rect bounds() {
        return bounds;
    }

    void place(Rect at) {
        bounds = at;
    }

    /** This box and every box under it, this one first, then its children's in order. */
    public List<Node> all() {
        var found = new ArrayList<Node>();
        collect(found);
        return found;
    }

    private void collect(List<Node> found) {
        found.add(this);
        children.forEach(child -> child.collect(found));
    }
}
