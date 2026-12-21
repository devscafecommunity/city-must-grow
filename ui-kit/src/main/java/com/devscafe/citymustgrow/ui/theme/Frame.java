package com.devscafe.citymustgrow.ui.theme;

/**
 * The textured boxes of a theme, each a nine-slice sprite: its corners kept, its edges and middle
 * tiled to any size ({@code textures/gui/sprites/kit/<name>.png} with its {@code .mcmeta}).
 */
public enum Frame {
    /** A screen's window: a wooden frame round a sheet of parchment. */
    WINDOW("window"),
    /** A sheet of parchment laid on the window: a section. */
    PAPER("paper"),
    /** Parchment pressed in: where a list or a field is. */
    INSET("inset"),
    /** A plate of wood: a title, a bar of tabs. */
    PLANK("plank"),
    BUTTON("button"),
    BUTTON_HOVER("button_hover"),
    BUTTON_PRESSED("button_pressed"),
    BUTTON_DISABLED("button_disabled"),
    /** A gauge's trough, and its fills by tone. */
    GAUGE("gauge"),
    GAUGE_GOOD("gauge_good"),
    GAUGE_ALARM("gauge_alarm"),
    GAUGE_ACCENT("gauge_accent"),
    /** A scroll bar's track and its thumb. */
    TRACK("track"),
    THUMB("thumb"),
    /** A small seal of a tone round a word. */
    BADGE("badge"),
    /** A checkbox, empty and ticked. */
    CHECK("check"),
    CHECK_ON("check_on"),
    /** Where a tree of nodes is laid: a ruled sheet, panned under its frame. */
    BOARD("board"),
    /** A node of a tree: open, done (gold-rimmed) and locked (bleached). */
    NODE("node"),
    NODE_DONE("node_done"),
    NODE_LOCKED("node_locked"),
    /** A slot of an inventory, pressed into the parchment. */
    SLOT("slot"),
    /** A dark room in a wooden rim, where someone stands whole in 3D ({@code Figure}). */
    STAGE("stage");

    private final String sprite;

    Frame(String sprite) {
        this.sprite = sprite;
    }

    /** The sprite's name under {@code kit/}. */
    public String sprite() {
        return sprite;
    }
}
