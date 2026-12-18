package com.devscafe.citymustgrow.core.defense.troop;

import java.util.Locale;

/**
 * The line of a troop tree a troop belongs to (decision {@code arvores-de-tropas} §3), after Mount &amp;
 * Blade: every soldier starts a {@link #RECRUIT}, serves as {@link #MILITIA}, and branches at tier 3
 * into one of the fighting lines. Mounted lines are designed but not shipped (no horses yet).
 */
public enum TroopLine {
    /** Tier 1: a villager just enlisted. */
    RECRUIT(false),
    /** Tier 2: drilled, the root of the branches. */
    MILITIA(false),
    /** Swords and axes, shields: the backbone. */
    INFANTRY(true),
    /** Spears and polearms: holds a line against charges. */
    POLEARM(true),
    /** Bows. */
    ARCHER(true),
    /** Crossbows: slower, harder hitting, for the cultures that have them. */
    CROSSBOW(true),
    /** Light and quick: scouts and skirmishers. */
    SKIRMISHER(true);

    private final boolean branch;

    TroopLine(boolean branch) {
        this.branch = branch;
    }

    /** Whether this is a line a militiaman branches into (not the common trunk). */
    public boolean branch() {
        return branch;
    }

    /** As written in data packs: {@code infantry}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static TroopLine of(String key) {
        return valueOf(key.toUpperCase(Locale.ROOT));
    }
}
