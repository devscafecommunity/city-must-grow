package com.devscafe.citymustgrow.client.map;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * What the kingdom's map can show, each a layer the player turns on or off (decision
 * mapa-do-reino): its name in the settings and the lang file, the icon its toggle and the legend
 * show, and the group its toggle sits in. A new kind of marker names the layer it belongs to.
 */
public enum MapLayer {
    TERRAIN(Group.LAND, MarkerIcon.LAND),
    REALMS(Group.LAND, MarkerIcon.BANNER),
    VILLAGES(Group.LAND, MarkerIcon.VILLAGE),
    /** What matters in a village (its center, guard posts, church, tavern, market...), read only close enough. */
    PLACES(Group.LAND, MarkerIcon.BELL, 0.5),
    ROADS(Group.LAND, MarkerIcon.ROAD),
    TRADE(Group.MOVING, MarkerIcon.CARAVAN),
    PARTIES(Group.MOVING, MarkerIcon.PARTY),
    PLAYERS(Group.MOVING, MarkerIcon.PLAYER),
    QUESTS(Group.YOURS, MarkerIcon.QUEST),
    ROUTE(Group.YOURS, MarkerIcon.FLAG),
    WAYPOINTS(Group.YOURS, MarkerIcon.MARK),
    BED_AND_DEATH(Group.YOURS, MarkerIcon.BED);

    /** Where a layer's toggle sits: the land, who moves on it, the player's own. */
    public enum Group { LAND, MOVING, YOURS }

    private final Group group;
    private final MarkerIcon icon;
    /** The fewest pixels per block its markers are drawn at: farther out they would crowd. */
    private final double closest;

    MapLayer(Group group, MarkerIcon icon) {
        this(group, icon, 0);
    }

    MapLayer(Group group, MarkerIcon icon, double closest) {
        this.group = group;
        this.icon = icon;
        this.closest = closest;
    }

    /** Whether its markers are drawn at {@code scale} pixels per block. */
    public boolean readsAt(double scale) {
        return scale >= closest;
    }

    public Group group() {
        return group;
    }

    public MarkerIcon icon() {
        return icon;
    }

    /** Its name in the settings file and in lang keys ({@code bed_and_death}). */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The layers of {@code group}, in order. */
    public static List<MapLayer> of(Group group) {
        return Arrays.stream(values()).filter(layer -> layer.group == group).toList();
    }
}
