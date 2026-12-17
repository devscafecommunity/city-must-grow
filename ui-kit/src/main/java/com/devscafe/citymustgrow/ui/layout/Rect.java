package com.devscafe.citymustgrow.ui.layout;

/** A box on the screen, in GUI pixels: its left, its top, its width and its height. */
public record Rect(int x, int y, int width, int height) {

    public static final Rect EMPTY = new Rect(0, 0, 0, 0);

    public Rect {
        width = Math.max(0, width);
        height = Math.max(0, height);
    }

    public int right() {
        return x + width;
    }

    public int bottom() {
        return y + height;
    }

    /** Whether the point is in the box (its right and bottom edges are not). */
    public boolean contains(double px, double py) {
        return px >= x && px < right() && py >= y && py < bottom();
    }

    /** The box less the insets. */
    public Rect inset(Insets insets) {
        return new Rect(x + insets.left(), y + insets.top(), width - insets.horizontal(), height - insets.vertical());
    }

    /** The part of the box in {@code other} too; an empty box where they do not meet. */
    public Rect intersect(Rect other) {
        int left = Math.max(x, other.x);
        int top = Math.max(y, other.y);
        int r = Math.min(right(), other.right());
        int b = Math.min(bottom(), other.bottom());
        return r <= left || b <= top ? new Rect(left, top, 0, 0) : new Rect(left, top, r - left, b - top);
    }

    /** A box of this size centered in this one. */
    public Rect centered(int w, int h) {
        return new Rect(x + (width - w) / 2, y + (height - h) / 2, w, h);
    }
}
