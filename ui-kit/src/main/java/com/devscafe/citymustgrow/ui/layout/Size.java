package com.devscafe.citymustgrow.ui.layout;

/** A width and a height, in GUI pixels. */
public record Size(int width, int height) {

    public static final Size ZERO = new Size(0, 0);

    public Size {
        width = Math.max(0, width);
        height = Math.max(0, height);
    }

    int along(Axis axis) {
        return axis == Axis.ROW ? width : height;
    }

    int across(Axis axis) {
        return axis == Axis.ROW ? height : width;
    }
}
