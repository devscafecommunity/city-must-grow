package com.devscafe.citymustgrow.client.map;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Every kind of thing the kingdom's map draws (decision mapa-do-reino, «Grupos no mapa»), by id:
 * the client side of the extension point. A new kind of party (bandits, an army, a military
 * caravan) is a {@link #register} of its look under {@code party/<kind>}, the name the server sends
 * in {@code KingdomMap.Party}; a new kind of mission, under {@code quest/<source>}. What has no look
 * of its own gets the plain party's or mission's.
 */
public final class MarkerKinds {

    private static final Map<String, MarkerKind> BY_ID = new ConcurrentHashMap<>();
    private static final List<MarkerKind> IN_ORDER = new CopyOnWriteArrayList<>();

    public static final MarkerKind VILLAGE = register(new MarkerKind("village", MapLayer.VILLAGES, MarkerIcon.VILLAGE, 0xE8D8B0,
            MarkerKind.Plate.BANNER, 40));
    public static final MarkerKind CAPITAL = register(new MarkerKind("capital", MapLayer.VILLAGES, MarkerIcon.CAPITAL, 0xFFD040,
            MarkerKind.Plate.BANNER, 42));
    public static final MarkerKind HOME = register(new MarkerKind("home", MapLayer.VILLAGES, MarkerIcon.VILLAGE, 0x60E060,
            MarkerKind.Plate.BANNER, 44));
    public static final MarkerKind CARAVAN = register(new MarkerKind("caravan", MapLayer.TRADE, MarkerIcon.CARAVAN, 0xE0A030,
            MarkerKind.Plate.NONE, 30));
    public static final MarkerKind PARTY = register(new MarkerKind("party", MapLayer.PARTIES, MarkerIcon.PARTY, 0xB0B0B0,
            MarkerKind.Plate.BANNER, 50));
    public static final MarkerKind PLAYER = register(new MarkerKind("player", MapLayer.PLAYERS, MarkerIcon.PLAYER, 0x60C0FF,
            MarkerKind.Plate.NAME, 60));
    public static final MarkerKind WAYPOINT = register(new MarkerKind("waypoint", MapLayer.WAYPOINTS, MarkerIcon.MARK, 0xE04040,
            MarkerKind.Plate.NAME, 20));
    public static final MarkerKind BED = register(new MarkerKind("bed", MapLayer.BED_AND_DEATH, MarkerIcon.BED, 0xD03030,
            MarkerKind.Plate.NONE, 10));
    public static final MarkerKind DEATH = register(new MarkerKind("death", MapLayer.BED_AND_DEATH, MarkerIcon.DEATH, 0xB0B0B0,
            MarkerKind.Plate.NONE, 11));
    public static final MarkerKind QUEST_OFFER = register(new MarkerKind("quest_offer", MapLayer.QUESTS, MarkerIcon.QUEST, 0xE0A800,
            MarkerKind.Plate.NONE, 70));
    public static final MarkerKind QUEST = register(new MarkerKind("quest", MapLayer.QUESTS, MarkerIcon.TARGET, 0x8050C0,
            MarkerKind.Plate.NONE, 72));
    public static final MarkerKind QUEST_SETTLE = register(new MarkerKind("quest_settle", MapLayer.QUESTS, MarkerIcon.SETTLE, 0x2E9A50,
            MarkerKind.Plate.NONE, 74));
    public static final MarkerKind RIVALS = register(new MarkerKind("quest/rivals", MapLayer.QUESTS, MarkerIcon.RIVALS, 0xC03A3A,
            MarkerKind.Plate.NONE, 73));
    public static final MarkerKind RUMOUR = register(new MarkerKind("quest/rumour", MapLayer.QUESTS, MarkerIcon.RUMOUR, 0x3A6AC0,
            MarkerKind.Plate.NONE, 73));
    /** The errands' places (decision missoes §11): each kind by the look of what it is about. */
    public static final MarkerKind QUEST_HIDEOUT = register(new MarkerKind("quest/hideout", MapLayer.QUESTS, MarkerIcon.HIDEOUT, 0xD04020,
            MarkerKind.Plate.NONE, 73));
    public static final MarkerKind QUEST_RAID = register(new MarkerKind("quest/raid", MapLayer.QUESTS, MarkerIcon.BANDITS, 0xC04030,
            MarkerKind.Plate.NONE, 73));
    public static final MarkerKind QUEST_HUNT = register(new MarkerKind("quest/hunt", MapLayer.QUESTS, MarkerIcon.TARGET, 0x5A9A30,
            MarkerKind.Plate.NONE, 73));
    public static final MarkerKind QUEST_FAMINE = register(new MarkerKind("quest/famine", MapLayer.QUESTS, MarkerIcon.CRATE, 0xC8A040,
            MarkerKind.Plate.NONE, 73));
    public static final MarkerKind QUEST_LETTER = register(new MarkerKind("quest/letter", MapLayer.QUESTS, MarkerIcon.FLAG, 0x3A8AF0,
            MarkerKind.Plate.NONE, 73));
    public static final MarkerKind QUEST_TALE = register(new MarkerKind("quest/tale", MapLayer.QUESTS, MarkerIcon.TANKARD, 0xB07030,
            MarkerKind.Plate.NONE, 73));
    /** A tavern where companions sit this week, and a player's retinue (decision tavernas-e-mercenarios). */
    public static final MarkerKind TAVERN = register(new MarkerKind("party/tavern", MapLayer.PARTIES, MarkerIcon.TANKARD, 0xC88A3A,
            MarkerKind.Plate.BANNER, 46));
    public static final MarkerKind RETINUE = register(new MarkerKind("party/retinue", MapLayer.PARTIES, MarkerIcon.PARTY, 0x3A8AC8,
            MarkerKind.Plate.BANNER, 52));
    /** A bandits' hideout, and a band of bandits on the road (decision bandidos-e-desvantagem). */
    public static final MarkerKind BANDIT_HUT = register(new MarkerKind("party/bandit_hut", MapLayer.PARTIES, MarkerIcon.HIDEOUT, 0xB03020,
            MarkerKind.Plate.BANNER, 48));
    public static final MarkerKind BANDITS = register(new MarkerKind("party/bandits", MapLayer.PARTIES, MarkerIcon.BANDITS, 0xC04030,
            MarkerKind.Plate.NONE, 54));

    /** The places of a village (decision mapa-do-reino, places of a village), under their village's mark. */
    public static final MarkerKind PLACE_CENTER = register(new MarkerKind("place/center", MapLayer.PLACES, MarkerIcon.BELL, 0xF0C040,
            MarkerKind.Plate.NONE, 34));
    public static final MarkerKind PLACE_SEAT = register(new MarkerKind("place/seat", MapLayer.PLACES, MarkerIcon.HALL, 0xE8D8B0,
            MarkerKind.Plate.NONE, 33));
    public static final MarkerKind PLACE_GUARD = register(new MarkerKind("place/guard", MapLayer.PLACES, MarkerIcon.TOWER, 0x9AA4B8,
            MarkerKind.Plate.NONE, 32));
    public static final MarkerKind PLACE_CHURCH = register(new MarkerKind("place/church", MapLayer.PLACES, MarkerIcon.CROSS, 0xF4F0E0,
            MarkerKind.Plate.NONE, 32));
    public static final MarkerKind PLACE_TAVERN = register(new MarkerKind("place/tavern", MapLayer.PLACES, MarkerIcon.TANKARD, 0xB07030,
            MarkerKind.Plate.NONE, 32));
    public static final MarkerKind PLACE_MARKET = register(new MarkerKind("place/market", MapLayer.PLACES, MarkerIcon.STALL, 0x40B060,
            MarkerKind.Plate.NONE, 32));
    public static final MarkerKind PLACE_WELL = register(new MarkerKind("place/well", MapLayer.PLACES, MarkerIcon.WELL, 0x3A8AF0,
            MarkerKind.Plate.NONE, 31));
    public static final MarkerKind PLACE_STOREHOUSE = register(new MarkerKind("place/storehouse", MapLayer.PLACES, MarkerIcon.CRATE,
            0xB08850, MarkerKind.Plate.NONE, 31));
    public static final MarkerKind PLACE_FORGE = register(new MarkerKind("place/forge", MapLayer.PLACES, MarkerIcon.ANVIL, 0xE06A30,
            MarkerKind.Plate.NONE, 31));

    private MarkerKinds() {
    }

    /** The look of a village's place of {@code kind} ({@code place/well}): its own, else the plain center's. */
    public static MarkerKind place(String kind) {
        return get(kind, PLACE_CENTER);
    }

    /** Adds a kind (or gives an id a new look); the kind itself, to keep. */
    public static MarkerKind register(MarkerKind kind) {
        var before = BY_ID.put(kind.id(), kind);
        if (before != null) {
            IN_ORDER.remove(before);
        }
        IN_ORDER.add(kind);
        return kind;
    }

    /** The kind of {@code id}, or {@code otherwise}. */
    public static MarkerKind get(String id, MarkerKind otherwise) {
        return BY_ID.getOrDefault(id, otherwise);
    }

    /** The look of a mission of {@code source}: its own, else the plain mission's. */
    public static MarkerKind quest(String source) {
        return get("quest/" + source, QUEST);
    }

    /** The look of a party of {@code kind}: its own, else the plain party's. */
    public static MarkerKind party(String kind) {
        return get("party/" + kind, PARTY);
    }

    /** Every kind, in the order registered: the legend. */
    public static List<MarkerKind> all() {
        return List.copyOf(IN_ORDER);
    }
}
