package com.devscafe.citymustgrow.common.map;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.quest.QuestMarks;
import com.devscafe.citymustgrow.common.social.SocialSavedData;
import com.devscafe.citymustgrow.core.network.Caravan;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Tells every player of a dimension who carries a kingdom's map what lies on it (decision
 * mapa-do-reino): the villages and their lands, the kingdoms (a capital and the villages of its
 * line), the roads, the caravans on the road and their routes, the other players, the player's bed
 * and home, the player's missions and what the villages offer ({@link QuestMarks}), and whoever else
 * moves on the map ({@link MapParties}). Sent every {@link #EVERY_STATUS} status broadcasts (seconds); nothing to those without a map.
 */
public final class KingdomMapFeed {

    /** Seconds between two sendings. */
    static final int EVERY_STATUS = 3;
    /** The land of a village reaches at least this far from its center, and this much past its last lot. */
    static final int LEAST_LAND = 24;
    static final int LAND_MARGIN = 8;
    /** Longer lines are thinned to this many points (the wire takes 256). */
    static final int MOST_POINTS = 200;

    private final ServerLevel level;
    private final VillagesSavedData villages;
    private final Supplier<Optional<VillageNetwork>> network;
    private int beat;
    private java.util.function.BooleanSupplier showPlayers = () -> true;
    /** The missions on the map: those of the running mod's, none without one. */
    private Supplier<Optional<QuestMarks>> quests = () -> CityMustGrow.running().map(mod -> new QuestMarks(mod.quests()));

    public KingdomMapFeed(ServerLevel level, VillagesSavedData villages, Supplier<Optional<VillageNetwork>> network) {
        this.level = level;
        this.villages = villages;
        this.network = network;
    }

    /** Whether the other players are shown (a server may hide them: {@code map.show_players}). */
    public KingdomMapFeed showingPlayers(java.util.function.BooleanSupplier show) {
        this.showPlayers = show;
        return this;
    }

    /** Where the missions on the map come from (tests: none, or another's). */
    public KingdomMapFeed withQuests(Supplier<Optional<QuestMarks>> marks) {
        this.quests = marks;
        return this;
    }

    /** One status broadcast (a second): every few, the map goes to those who carry one. */
    public void beat() {
        if (++beat % EVERY_STATUS != 0) {
            return;
        }
        var carriers = level.players().stream().filter(player -> !player.isSpectator() && KingdomMapItem.carries(player)).toList();
        if (carriers.isEmpty()) {
            return;
        }
        var shared = shared();
        for (var player : carriers) {
            ClientPayloads.send(player, forPlayer(shared, player));
        }
    }

    /** What every carrier of this dimension sees alike. */
    public KingdomMap shared() {
        var all = villages.all().stream().sorted(Comparator.comparing(Village::id)).toList();
        var net = network.get();
        // Kingdoms: the capital of a village's line; a village of no crowned line is of none.
        var realmOf = new TreeMap<VillageId, Integer>();
        var realms = new ArrayList<KingdomMap.Realm>();
        var realmByCapital = new TreeMap<VillageId, Integer>();
        net.ifPresent(n -> all.forEach(village -> n.colonies().capitalOf(village.id()).ifPresent(capital -> {
            int index = realmByCapital.computeIfAbsent(capital, key -> {
                var name = all.stream().filter(v -> v.id().equals(key)).findFirst().map(Village::name).orElse("?");
                realms.add(new KingdomMap.Realm(name, colour(key)));
                return realms.size() - 1;
            });
            realmOf.put(village.id(), index);
        })));
        var places = new ArrayList<KingdomMap.Place>();
        for (var village : all) {
            var center = village.site().center();
            boolean capital = net.flatMap(n -> n.colonies().capitalOf(village.id())).filter(village.id()::equals).isPresent();
            places.add(new KingdomMap.Place(village.name(), center.x(), center.z(), village.level(), land(village),
                    realmOf.getOrDefault(village.id(), -1), capital));
        }
        var roads = new ArrayList<KingdomMap.Line>();
        var trade = new ArrayList<KingdomMap.TradeRoute>();
        net.ifPresent(n -> {
            n.roads().values().forEach(road -> roads.add(line(road)));
            var names = new TreeMap<VillageId, Village>();
            all.forEach(village -> names.put(village.id(), village));
            for (var caravan : n.caravans()) {
                var from = names.get(caravan.from());
                var to = names.get(caravan.to());
                if (from == null || to == null) {
                    continue;
                }
                var way = n.road(Link.between(caravan.from(), caravan.to())).map(KingdomMapFeed::line)
                        .map(line -> towards(line, from))
                        .orElseGet(() -> new KingdomMap.Line(List.of(point(from), point(to))));
                trade.add(new KingdomMap.TradeRoute(way, from.name(), to.name(), progress(caravan, n)));
            }
        });
        var offered = quests.get().map(marks -> marks.offered(level, all)).orElse(List.of());
        return new KingdomMap(places, realms, roads, trade, List.of(), Optional.empty(), "").with(offered, MapParties.in(level));
    }

    /** The shared map, with the other players, the player's bed and home. */
    public KingdomMap forPlayer(KingdomMap shared, ServerPlayer player) {
        var others = !showPlayers.getAsBoolean() ? List.<KingdomMap.Mark>of() : level.players().stream()
                .filter(other -> other != player && !other.isSpectator())
                .map(other -> new KingdomMap.Mark(other.getGameProfile().name(), other.getBlockX(), other.getBlockZ()))
                .toList();
        var respawn = player.getRespawnConfig();
        Optional<KingdomMap.Mark> bed = respawn == null ? Optional.empty()
                : Optional.of(respawn.respawnData()).filter(data -> data.dimension().equals(level.dimension()))
                        .map(data -> new KingdomMap.Mark("", data.pos().getX(), data.pos().getZ()));
        var social = level.getDataStorage().computeIfAbsent(SocialSavedData.TYPE);
        String home = social.heart(player.getUUID()).married()
                .flatMap(wed -> villages.find(wed.village())).map(Village::name).orElse("");
        // The player's missions first, then what the villages offer.
        var missions = new ArrayList<>(quests.get().map(marks -> marks.taken(player, level)).orElse(List.of()));
        missions.addAll(shared.quests());
        return new KingdomMap(shared.places(), shared.realms(), shared.roads(), shared.trade(), others, bed, home, missions,
                shared.parties());
    }

    /** How far a village's land reaches: past its farthest lot, never less than {@link #LEAST_LAND}. */
    static int land(Village village) {
        var center = village.site().center();
        int reach = LEAST_LAND;
        for (var lot : village.plan().lots()) {
            int dx = Math.max(Math.abs(lot.origin().x() - center.x()), Math.abs(lot.maxX() - center.x()));
            int dz = Math.max(Math.abs(lot.origin().z() - center.z()), Math.abs(lot.maxZ() - center.z()));
            reach = Math.max(reach, (int) Math.ceil(Math.hypot(dx, dz)) + LAND_MARGIN);
        }
        return reach;
    }

    /** A kingdom's colour, the same for it always: a strong hue from its capital's id. */
    static int colour(VillageId capital) {
        long bits = capital.value().getMostSignificantBits() ^ capital.value().getLeastSignificantBits();
        double hue = Math.floorMod(bits, 360L) / 60.0;
        double value = 0.85;
        double chroma = value * 0.65;
        double x = chroma * (1 - Math.abs(hue % 2 - 1));
        double[] rgb = switch ((int) hue) {
            case 0 -> new double[] {chroma, x, 0};
            case 1 -> new double[] {x, chroma, 0};
            case 2 -> new double[] {0, chroma, x};
            case 3 -> new double[] {0, x, chroma};
            case 4 -> new double[] {x, 0, chroma};
            default -> new double[] {chroma, 0, x};
        };
        double m = value - chroma;
        return (int) Math.round((rgb[0] + m) * 255) << 16 | (int) Math.round((rgb[1] + m) * 255) << 8
                | (int) Math.round((rgb[2] + m) * 255);
    }

    static KingdomMap.Line line(Road road) {
        var points = road.waypoints();
        int step = Math.max(1, (int) Math.ceil(points.size() / (double) MOST_POINTS));
        var line = new ArrayList<KingdomMap.Point>();
        for (int i = 0; i < points.size(); i += step) {
            line.add(point(points.get(i)));
        }
        if ((points.size() - 1) % step != 0) {
            line.add(point(points.getLast()));
        }
        return new KingdomMap.Line(line);
    }

    /** The line run from the end nearer {@code from}. */
    private static KingdomMap.Line towards(KingdomMap.Line line, Village from) {
        var center = from.site().center();
        var first = line.points().getFirst();
        var last = line.points().getLast();
        long toFirst = (long) (first.x() - center.x()) * (first.x() - center.x()) + (long) (first.z() - center.z()) * (first.z() - center.z());
        long toLast = (long) (last.x() - center.x()) * (last.x() - center.x()) + (long) (last.z() - center.z()) * (last.z() - center.z());
        if (toFirst <= toLast) {
            return line;
        }
        return new KingdomMap.Line(new ArrayList<>(line.points()).reversed());
    }

    /** How far along its way a caravan is, by its days on the road. */
    private float progress(Caravan caravan, VillageNetwork network) {
        double today = network.nextDay() - 1 + Math.floorMod(level.getDayTime(), 24_000L) / 24_000.0;
        double days = Math.max(1, caravan.arrivalDay() - caravan.departureDay());
        return (float) Math.clamp((today - caravan.departureDay()) / days, 0, 1);
    }

    private static KingdomMap.Point point(RoadPoint point) {
        return new KingdomMap.Point(point.x(), point.z());
    }

    private static KingdomMap.Point point(Village village) {
        var center = village.site().center();
        return new KingdomMap.Point(center.x(), center.z());
    }
}
