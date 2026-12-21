package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.protocol.KingdomMap;
import com.devscafe.citymustgrow.protocol.Spoken;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.IntStream;
import net.minecraft.network.chat.Component;

/**
 * Everything the kingdom's map draws as a marker, each made by its source from what the server
 * said and what the player keeps (decision mapa-do-reino, «Grupos no mapa»): villages, caravans,
 * other parties, players, the player's marks, bed and last death, and missions. A source is a row
 * of {@link #SOURCES}; a new one (a kind of party with its own wire) is one more row. Pure: the map
 * in hand, the minimap and the tests read the same markers.
 */
public final class MapMarkers {

    /** How far apart (pixels) several missions over one village are drawn, and how high over its mark. */
    static final int SPACING = 10;
    static final int RAISED = -11;

    /** What the markers are made of. */
    public record Context(KingdomMap map, List<Waypoints.Waypoint> marks, Optional<int[]> death, Function<Spoken, Component> words) {
    }

    /** Every source, in turn. */
    static final List<Function<Context, List<MapMarker>>> SOURCES = List.of(MapMarkers::villages, MapMarkers::places,
            MapMarkers::caravans, MapMarkers::parties, MapMarkers::players, MapMarkers::waypoints, MapMarkers::bedAndDeath,
            MapMarkers::quests);

    /** The kind of party the server sends a village's places as ({@code place/well}). */
    static final String PLACE = "place/";
    /** How far beside its village's mark (pixels) the village's center is drawn: the two stand on one spot. */
    static final int BESIDE = 9;

    private MapMarkers() {
    }

    /** Every marker, the lowest drawn first. */
    public static List<MapMarker> of(Context context) {
        var all = new ArrayList<MapMarker>();
        SOURCES.forEach(source -> all.addAll(source.apply(context)));
        all.sort(Comparator.comparingInt(marker -> marker.kind().order()));
        return all;
    }

    /** Where {@code marker} is drawn on the screen of {@code view}: its place, nudged. */
    public static double[] onScreen(MapMarker marker, MapView view) {
        var p = view.toScreen(marker.x(), marker.z());
        return new double[] {p[0] + marker.dx(), p[1] + marker.dy()};
    }

    /** The marker drawn nearest the screen point, within {@code reach} pixels; the one drawn on top of a tie. */
    public static Optional<MapMarker> at(List<MapMarker> markers, MapView view, double x, double y, double reach) {
        MapMarker best = null;
        double nearest = reach;
        for (var marker : markers) {
            var p = onScreen(marker, view);
            double distance = Math.hypot(p[0] - x, p[1] - y);
            if (distance <= nearest) {
                best = marker;
                nearest = distance;
            }
        }
        return Optional.ofNullable(best);
    }

    /** The key a mission is selected by: a mission being done by its id, one offered by its origin. */
    public static String questKey(KingdomMap.QuestPin pin) {
        return questKey(pin.id(), pin.origin());
    }

    public static String questKey(long id, String origin) {
        return id != 0 ? "quest:" + id : "offer:" + origin;
    }

    static List<MapMarker> villages(Context context) {
        var map = context.map();
        return map.places().stream().map(place -> {
            boolean home = place.name().equals(map.home());
            var kind = home ? MarkerKinds.HOME : place.capital() ? MarkerKinds.CAPITAL : MarkerKinds.VILLAGE;
            var details = new ArrayList<Component>();
            details.add(Component.translatable("citymustgrow.map.level", place.level()));
            realm(map, place).ifPresent(realm -> details.add(Component.translatable(
                    place.capital() ? "citymustgrow.map.capital_of" : "citymustgrow.map.realm", realm.name())));
            if (home) {
                details.add(Component.translatable("citymustgrow.map.home"));
            }
            long offers = map.quests().stream().filter(pin -> pin.offered() && pin.village().equals(place.name())).count();
            if (offers > 0) {
                details.add(Component.translatable("citymustgrow.map.offers", offers));
            }
            int tint = realm(map, place).map(KingdomMap.Realm::color).orElse(MapMarker.OWN_COLOUR);
            return new MapMarker(kind, "village:" + place.name(), place.x() + 0.5, place.z() + 0.5, Component.literal(place.name()),
                    details, home || place.capital() ? MapMarker.OWN_COLOUR : tint, 0, 0,
                    Optional.of(new KingdomMapState.Destination(place.x(), place.z(), place.name())));
        }).toList();
    }

    private static Optional<KingdomMap.Realm> realm(KingdomMap map, KingdomMap.Place place) {
        return place.realm() >= 0 && place.realm() < map.realms().size() ? Optional.of(map.realms().get(place.realm())) : Optional.empty();
    }

    static List<MapMarker> caravans(Context context) {
        var trade = context.map().trade();
        return IntStream.range(0, trade.size()).boxed().flatMap(index -> {
            var route = trade.get(index);
            return MapPainter.along(route.way().points(), route.progress()).stream().map(at -> new MapMarker(MarkerKinds.CARAVAN,
                    "caravan:" + index, at[0], at[1], Component.translatable("citymustgrow.map.caravan", route.from(), route.to()),
                    List.of(Component.translatable("citymustgrow.map.caravan.along", Math.round(route.progress() * 100))),
                    MapMarker.OWN_COLOUR, 0, 0, Optional.of(new KingdomMapState.Destination((int) Math.floor(at[0]), (int) Math.floor(at[1]),
                    route.to()))));
        }).toList();
    }

    /**
     * What matters in each village (its center, seat, guard posts, church, tavern, market, well,
     * storehouse, forge), sent as parties of kind {@code place/...}: a mark of the place's look, its
     * name the kind's, its village and building in the tooltip. The center stands where the village's
     * own mark does: it is drawn beside it.
     */
    static List<MapMarker> places(Context context) {
        var parties = context.map().parties();
        return IntStream.range(0, parties.size()).filter(index -> parties.get(index).kind().startsWith(PLACE)).mapToObj(index -> {
            var place = parties.get(index);
            var kind = MarkerKinds.place(place.kind());
            var details = new ArrayList<Component>();
            details.add(Component.literal(place.name()));
            if (!place.detail().isEmpty()) {
                details.add(Component.translatableWithFallback("citymustgrow.building." + place.detail(), building(place.detail())));
            }
            return new MapMarker(kind, "place:" + index, place.x() + 0.5, place.z() + 0.5, Component.translatable(kind.langKey()),
                    details, MapMarker.OWN_COLOUR, kind == MarkerKinds.PLACE_CENTER ? BESIDE : 0, 0,
                    Optional.of(new KingdomMapState.Destination(place.x(), place.z(), place.name())));
        }).toList();
    }

    /** A building's id read as words, for one with no line in the lang file ({@code archer_tower}: Archer tower). */
    static String building(String path) {
        var words = path.replace('_', ' ');
        return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    static List<MapMarker> parties(Context context) {
        var parties = context.map().parties();
        return IntStream.range(0, parties.size()).filter(index -> !parties.get(index).kind().startsWith(PLACE)).mapToObj(index -> {
            var party = parties.get(index);
            var details = party.detail().isEmpty() ? List.<Component>of() : List.<Component>of(Component.literal(party.detail()));
            return new MapMarker(MarkerKinds.party(party.kind()), "party:" + index, party.x() + 0.5, party.z() + 0.5,
                    partyName(party.name()), details, MapMarker.OWN_COLOUR, 0, 0,
                    Optional.of(new KingdomMapState.Destination(party.x(), party.z(), party.name())));
        }).toList();
    }

    /** A party's name: a key of the mod's (a hideout, a band of bandits) is translated, anything else is a name. */
    static Component partyName(String name) {
        return name.startsWith("citymustgrow.") ? Component.translatable(name) : Component.literal(name);
    }

    static List<MapMarker> players(Context context) {
        return context.map().players().stream().map(player -> new MapMarker(MarkerKinds.PLAYER, "player:" + player.name(),
                player.x() + 0.5, player.z() + 0.5, Component.literal(player.name()), List.of(), MapMarker.OWN_COLOUR, 0, 0,
                Optional.of(new KingdomMapState.Destination(player.x(), player.z(), player.name())))).toList();
    }

    static List<MapMarker> waypoints(Context context) {
        return context.marks().stream().map(mark -> new MapMarker(MarkerKinds.WAYPOINT, "mark:" + mark.name() + "@" + mark.x() + "," + mark.z(),
                mark.x() + 0.5, mark.z() + 0.5, Component.literal(mark.name()), List.of(Component.translatable("citymustgrow.map.mark.tip")),
                mark.color(), 0, 0, Optional.of(new KingdomMapState.Destination(mark.x(), mark.z(), mark.name())))).toList();
    }

    static List<MapMarker> bedAndDeath(Context context) {
        var marks = new ArrayList<MapMarker>();
        context.map().bed().ifPresent(bed -> marks.add(new MapMarker(MarkerKinds.BED, "bed", bed.x() + 0.5, bed.z() + 0.5,
                Component.translatable(MarkerKinds.BED.langKey()), List.of(), MapMarker.OWN_COLOUR, 0, 0,
                Optional.of(new KingdomMapState.Destination(bed.x(), bed.z(), "")))));
        context.death().ifPresent(death -> marks.add(new MapMarker(MarkerKinds.DEATH, "death", death[0] + 0.5, death[1] + 0.5,
                Component.translatable(MarkerKinds.DEATH.langKey()), List.of(), MapMarker.OWN_COLOUR, 0, 0,
                Optional.of(new KingdomMapState.Destination(death[0], death[1], "")))));
        return marks;
    }

    /**
     * Missions: one offered is a mark over its village; one being done is a seal of its kind at each
     * person still to see, and the giver's seal once it may be settled. Whoever is out of sight is at
     * their village's center: those marks stand over the village's own, side by side. Marching to any
     * of them heads for the mission's most pressing place, and follows it.
     */
    static List<MapMarker> quests(Context context) {
        var marks = new ArrayList<MapMarker>();
        var over = new java.util.LinkedHashMap<KingdomMap.Point, Integer>();
        Function<KingdomMap.Point, Integer> next = point -> over.merge(point, 1, Integer::sum) - 1;
        for (var pin : context.map().quests()) {
            var title = context.words().apply(pin.title());
            var key = questKey(pin);
            var march = Optional.of(new KingdomMapState.Destination(pin.goal().x(), pin.goal().z(), title.getString(), key));
            if (pin.offered()) {
                marks.add(new MapMarker(MarkerKinds.QUEST_OFFER, key, pin.giverAt().x() + 0.5, pin.giverAt().z() + 0.5, title,
                        List.of(Component.translatable("citymustgrow.map.quest.offered", pin.giver(), pin.village()),
                                Component.translatable("citymustgrow.map.quest.days_given", pin.days())),
                        MapMarker.OWN_COLOUR, next.apply(pin.giverAt()) * SPACING, RAISED, march));
            }
            for (var target : pin.targets()) {
                var kind = target.settle() ? MarkerKinds.QUEST_SETTLE : MarkerKinds.quest(pin.source());
                var details = new ArrayList<Component>();
                details.add(target.isPlace() ? Component.translatable("citymustgrow.map.quest.go", place(target))
                        : Component.translatable(target.settle() ? "citymustgrow.map.quest.settle" : "citymustgrow.map.quest.talk",
                        target.who()));
                if (!target.seen()) {
                    details.add(Component.translatable("citymustgrow.map.quest.unseen", pin.village()));
                }
                details.add(Component.translatable("citymustgrow.map.quest.days_left", pin.days()));
                int dx = target.seen() ? 0 : next.apply(target.at()) * SPACING;
                marks.add(new MapMarker(kind, key, target.at().x() + 0.5, target.at().z() + 0.5, title, details, MapMarker.OWN_COLOUR,
                        dx, target.seen() ? 0 : RAISED, march));
            }
        }
        return marks;
    }

    /** A mission's place as the map names it: its own name (a village's), else the words for its kind ({@code the hideout}). */
    static Component place(KingdomMap.Target target) {
        return target.who().isEmpty() ? Component.translatable("citymustgrow.quest.place." + target.place()) : Component.literal(target.who());
    }
}
