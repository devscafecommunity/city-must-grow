package com.devscafe.citymustgrow.ui.layout;

import java.util.List;

/**
 * Lays out a tree of {@link Node}s in a box: every box gets its {@link Node#bounds}.
 *
 * <p>Two passes. Measuring asks each box how big it would be given the width it may take: a fixed
 * side is what it says; one fitted to its content is the content (its children laid along its axis,
 * with their gaps, or a leaf's own) and its padding; a share ({@link Sizing.Fill}) is as big as its
 * content, and then whatever its parent has left. Arranging then splits each box's inside among its
 * children: along the axis the fixed and fitted take theirs, and the shares split the rest by weight
 * (with none, the room left goes before, round or between them: {@link Node#along}); across it a
 * child takes the whole of it if it fills or its parent stretches, else its own size, put where its
 * parent aligns it. A {@link Axis#STACK} puts every child on the whole inside. Nothing is ever given
 * more room than its parent has: what does not fit is cut, not overflowed.
 */
public final class Layout {

    private Layout() {
    }

    /** Lays the tree out in {@code area}: the root takes all of it. */
    public static void solve(Node root, Rect area) {
        arrange(root, area);
    }

    /** How big the box would be given {@code maxWidth}: its padding and its content, or its fixed size. */
    public static Size measure(Node node, int maxWidth) {
        var padding = node.padding();
        int innerWidth = node.width() instanceof Sizing.Fixed fixed ? fixed.pixels() - padding.horizontal()
                : maxWidth - padding.horizontal();
        var content = contentOf(node, Math.max(0, innerWidth));
        int w = node.width() instanceof Sizing.Fixed fixed ? fixed.pixels() : content.width() + padding.horizontal();
        int h = node.height() instanceof Sizing.Fixed fixed ? fixed.pixels() : content.height() + padding.vertical();
        return new Size(Math.max(w, node.minWidth()), Math.max(h, node.minHeight()));
    }

    private static Size contentOf(Node node, int maxWidth) {
        var own = node.content(maxWidth);
        if (!node.laysOutChildren() || node.children().isEmpty()) {
            return own;
        }
        var children = node.children();
        int w = 0;
        int h = 0;
        switch (node.axis()) {
            case ROW -> {
                int left = maxWidth - node.gap() * (children.size() - 1);
                for (var child : children) {
                    var size = measure(child, Math.max(0, left));
                    w += size.width();
                    h = Math.max(h, size.height());
                }
                w += node.gap() * (children.size() - 1);
            }
            case COLUMN -> {
                for (var child : children) {
                    var size = measure(child, maxWidth);
                    w = Math.max(w, size.width());
                    h += size.height();
                }
                h += node.gap() * (children.size() - 1);
            }
            case STACK -> {
                for (var child : children) {
                    var size = measure(child, maxWidth);
                    w = Math.max(w, size.width());
                    h = Math.max(h, size.height());
                }
            }
        }
        return new Size(Math.max(w, own.width()), Math.max(h, own.height()));
    }

    private static void arrange(Node node, Rect at) {
        node.place(at);
        if (!node.laysOutChildren() || node.children().isEmpty()) {
            return;
        }
        var inside = at.inset(node.padding());
        var children = node.children();
        if (node.axis() == Axis.STACK) {
            children.forEach(child -> arrange(child, across(node, child, inside, inside.x(), inside.y(), inside.width(),
                    inside.height(), Axis.STACK)));
            return;
        }
        var axis = node.axis();
        int room = axis == Axis.ROW ? inside.width() : inside.height();
        int gaps = node.gap() * (children.size() - 1);
        int[] main = new int[children.size()];
        int taken = gaps;
        int weights = 0;
        for (int i = 0; i < children.size(); i++) {
            var child = children.get(i);
            var sizing = axis == Axis.ROW ? child.width() : child.height();
            if (sizing instanceof Sizing.Fill fill) {
                weights += fill.weight();
                continue;
            }
            // A column's children are measured at its width; a row's at what is left of it.
            var size = measure(child, axis == Axis.ROW ? Math.max(0, room - taken) : inside.width());
            main[i] = Math.max(0, Math.min(size.along(axis), room - taken));
            taken += main[i];
        }
        int left = Math.max(0, room - taken);
        if (weights > 0) {
            int given = 0;
            int seen = 0;
            for (int i = 0; i < children.size(); i++) {
                var sizing = axis == Axis.ROW ? children.get(i).width() : children.get(i).height();
                if (sizing instanceof Sizing.Fill fill) {
                    seen += fill.weight();
                    // Rounded so the shares add up to all that was left.
                    int upTo = left * seen / weights;
                    main[i] = upTo - given;
                    given = upTo;
                }
            }
            left = 0;
        }
        int offset = 0;
        int between = 0;
        switch (node.along()) {
            case CENTER -> offset = left / 2;
            case END -> offset = left;
            case BETWEEN -> between = children.size() > 1 ? left / (children.size() - 1) : 0;
            default -> { }
        }
        int cursor = (axis == Axis.ROW ? inside.x() : inside.y()) + offset;
        for (int i = 0; i < children.size(); i++) {
            var child = children.get(i);
            var box = axis == Axis.ROW ? across(node, child, inside, cursor, inside.y(), main[i], inside.height(), axis)
                    : across(node, child, inside, inside.x(), cursor, inside.width(), main[i], axis);
            arrange(child, box);
            cursor += main[i] + node.gap() + between;
        }
    }

    /** The child's box in a slot of the parent: its size across the axis and where it sits. */
    private static Rect across(Node parent, Node child, Rect inside, int x, int y, int slotWidth, int slotHeight, Axis axis) {
        if (axis == Axis.ROW) {
            int h = crossSize(parent.across(), child.height(), () -> measure(child, slotWidth).height(), slotHeight);
            return new Rect(x, place(parent.across(), y, slotHeight, h), slotWidth, h);
        }
        if (axis == Axis.COLUMN) {
            int w = crossSize(parent.across(), child.width(), () -> measure(child, slotWidth).width(), slotWidth);
            return new Rect(place(parent.across(), x, slotWidth, w), y, w, slotHeight);
        }
        int w = crossSize(parent.across(), child.width(), () -> measure(child, slotWidth).width(), slotWidth);
        int h = crossSize(parent.across(), child.height(), () -> measure(child, w).height(), slotHeight);
        return new Rect(place(parent.across(), x, slotWidth, w), place(parent.across(), y, slotHeight, h), w, h);
    }

    private static int crossSize(Align align, Sizing sizing, java.util.function.IntSupplier measured, int slot) {
        if (sizing instanceof Sizing.Fill || align == Align.STRETCH && !(sizing instanceof Sizing.Fixed)) {
            return slot;
        }
        return Math.min(slot, measured.getAsInt());
    }

    private static int place(Align align, int start, int slot, int size) {
        return switch (align) {
            case CENTER -> start + (slot - size) / 2;
            case END -> start + slot - size;
            default -> start;
        };
    }

    /**
     * Every box under the point, in the order they are asked to answer a click or a scroll: the
     * deepest of the last drawn first, then what lies beneath it, each box after its children. A box
     * drawn over another (a stack's overlay, a message on an empty list) does not hide the one
     * beneath from the pointer: if it does not answer, the one beneath is asked.
     */
    public static List<Node> under(Node root, double x, double y) {
        var under = new java.util.ArrayList<Node>();
        collectUnder(root, x, y, under);
        return under;
    }

    private static void collectUnder(Node node, double x, double y, List<Node> under) {
        if (!node.bounds().contains(x, y)) {
            return;
        }
        var children = node.children();
        for (int i = children.size() - 1; i >= 0; i--) {
            collectUnder(children.get(i), x, y, under);
        }
        under.add(node);
    }

    /** The deepest box under the point, the last drawn first: what the pointer is on. */
    public static List<Node> path(Node root, double x, double y) {
        var path = new java.util.ArrayList<Node>();
        var at = root;
        while (at != null && at.bounds().contains(x, y)) {
            path.add(at);
            Node next = null;
            var children = at.children();
            for (int i = children.size() - 1; i >= 0 && next == null; i--) {
                if (children.get(i).bounds().contains(x, y)) {
                    next = children.get(i);
                }
            }
            at = next;
        }
        return path;
    }
}
