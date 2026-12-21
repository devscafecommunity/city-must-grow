package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, every few seconds while the player carries a kingdom's map: what the map knows
 * that the player cannot see for themselves (decision mapa-do-reino). The land itself the client
 * draws from what the player has explored; this is what lies on it: the villages and their lands,
 * the kingdoms they make, the roads, the trade routes with their caravans, the other players, the
 * player's bed and the village they call home; the player's missions and what the villages offer,
 * each where it sends them; and whoever else moves on the map by a kind of its own.
 *
 * @param places  the villages of this dimension
 * @param realms  the kingdoms the places belong to
 * @param roads   the roads between villages, as lines of turning points
 * @param trade   the trade routes walked now, each with where its caravan is
 * @param players the other players of this dimension
 * @param bed     where the player respawns, if in this dimension
 * @param home    the village the player calls home (married into, or set), or empty
 * @param quests  the player's missions being done and what the villages on the map offer, each where it sends the player
 * @param parties whoever else moves on the map by a kind of its own (bandits, armies...): drawn by the kind's look
 */
public record KingdomMap(List<Place> places, List<Realm> realms, List<Line> roads, List<TradeRoute> trade,
                         List<Mark> players, Optional<Mark> bed, String home, List<QuestPin> quests, List<Party> parties)
        implements CustomPacketPayload {

    public static final KingdomMap EMPTY = new KingdomMap(List.of(), List.of(), List.of(), List.of(), List.of(),
            Optional.empty(), "");

    public KingdomMap {
        places = List.copyOf(places);
        realms = List.copyOf(realms);
        roads = List.copyOf(roads);
        trade = List.copyOf(trade);
        players = List.copyOf(players);
        quests = List.copyOf(quests);
        parties = List.copyOf(parties);
    }

    /** A map with no missions and no other parties on it. */
    public KingdomMap(List<Place> places, List<Realm> realms, List<Line> roads, List<TradeRoute> trade, List<Mark> players,
                      Optional<Mark> bed, String home) {
        this(places, realms, roads, trade, players, bed, home, List.of(), List.of());
    }

    /** The same map, with these missions and parties on it. */
    public KingdomMap with(List<QuestPin> missions, List<Party> others) {
        return new KingdomMap(places, realms, roads, trade, players, bed, home, missions, others);
    }

    /** A point of a line, in world columns. */
    public record Point(int x, int z) {

        static final StreamCodec<FriendlyByteBuf, Point> CODEC = StreamCodec.of(
                (buffer, point) -> {
                    buffer.writeInt(point.x());
                    buffer.writeInt(point.z());
                },
                buffer -> new Point(buffer.readInt(), buffer.readInt()));
    }

    /** A line on the map: a road, a route. At most {@code 256} points (longer ones are thinned before sending). */
    public record Line(List<Point> points) {

        static final StreamCodec<FriendlyByteBuf, Line> CODEC = StreamCodec.of(
                (buffer, line) -> Wire.writeList(buffer, line.points(), Point.CODEC),
                buffer -> new Line(Wire.readList(buffer, Point.CODEC)));
    }

    /**
     * A village on the map.
     *
     * @param radius  how far its land reaches from its center
     * @param realm   the index of its kingdom in {@link #realms}, or -1 for a village of no kingdom
     * @param capital whether it is its kingdom's capital
     */
    public record Place(String name, int x, int z, int level, int radius, int realm, boolean capital) {

        static final StreamCodec<FriendlyByteBuf, Place> CODEC = StreamCodec.of(
                (buffer, place) -> {
                    buffer.writeUtf(place.name(), Wire.MAX_STRING);
                    buffer.writeInt(place.x());
                    buffer.writeInt(place.z());
                    buffer.writeVarInt(place.level());
                    buffer.writeVarInt(place.radius());
                    buffer.writeVarInt(place.realm() + 1);
                    buffer.writeBoolean(place.capital());
                },
                buffer -> new Place(Wire.readString(buffer), buffer.readInt(), buffer.readInt(), buffer.readVarInt(),
                        Math.clamp(buffer.readVarInt(), 0, MAX_RADIUS), buffer.readVarInt() - 1, buffer.readBoolean()));
    }

    /** A kingdom: its name (its capital's) and the colour its lands are drawn in (RGB). */
    public record Realm(String name, int color) {

        static final StreamCodec<FriendlyByteBuf, Realm> CODEC = StreamCodec.of(
                (buffer, realm) -> {
                    buffer.writeUtf(realm.name(), Wire.MAX_STRING);
                    buffer.writeInt(realm.color());
                },
                buffer -> new Realm(Wire.readString(buffer), buffer.readInt()));
    }

    /**
     * A trade route walked now: the way, the two villages, and how far along it the caravan is (0 at
     * {@code from}, 1 at {@code to}).
     */
    public record TradeRoute(Line way, String from, String to, float progress) {

        static final StreamCodec<FriendlyByteBuf, TradeRoute> CODEC = StreamCodec.of(
                (buffer, route) -> {
                    Line.CODEC.encode(buffer, route.way());
                    buffer.writeUtf(route.from(), Wire.MAX_STRING);
                    buffer.writeUtf(route.to(), Wire.MAX_STRING);
                    buffer.writeFloat(route.progress());
                },
                buffer -> new TradeRoute(Line.CODEC.decode(buffer), Wire.readString(buffer), Wire.readString(buffer),
                        Math.clamp(buffer.readFloat(), 0F, 1F)));
    }

    /** A named point: a player, a bed. */
    public record Mark(String name, int x, int z) {

        static final StreamCodec<FriendlyByteBuf, Mark> CODEC = StreamCodec.of(
                (buffer, mark) -> {
                    buffer.writeUtf(mark.name(), Wire.MAX_STRING);
                    buffer.writeInt(mark.x());
                    buffer.writeInt(mark.z());
                },
                buffer -> new Mark(Wire.readString(buffer), buffer.readInt(), buffer.readInt()));
    }

    /**
     * Where a mission sends the player (decision missoes, «No mapa»): a mission being done
     * ({@code id} above 0) or one a village on the map offers ({@code id} 0, taken by its
     * {@code origin} at the village's board or from its giver).
     *
     * @param source  the kind of mission ({@code rivals}, {@code rumour}): how the map draws it
     * @param title   its title, worded by the client
     * @param giverAt where the giver is (their village's center while their body is out of sight)
     * @param targets the people still to see, the most pressing first; none for an offer
     * @param days    days left to settle it (for an offer, the days it gives)
     */
    public record QuestPin(long id, String source, String origin, Spoken title, String village, String giver, Point giverAt,
                           List<Target> targets, int days) {

        static final StreamCodec<FriendlyByteBuf, QuestPin> CODEC = StreamCodec.of(
                (buffer, pin) -> {
                    buffer.writeVarLong(pin.id());
                    buffer.writeUtf(pin.source(), Wire.MAX_STRING);
                    buffer.writeUtf(pin.origin(), Wire.MAX_STRING);
                    Spoken.CODEC.encode(buffer, pin.title());
                    buffer.writeUtf(pin.village(), Wire.MAX_STRING);
                    buffer.writeUtf(pin.giver(), Wire.MAX_STRING);
                    Point.CODEC.encode(buffer, pin.giverAt());
                    Wire.writeList(buffer, pin.targets(), Target.CODEC);
                    buffer.writeVarInt(pin.days());
                },
                buffer -> new QuestPin(buffer.readVarLong(), Wire.readString(buffer), Wire.readString(buffer),
                        Spoken.CODEC.decode(buffer), Wire.readString(buffer), Wire.readString(buffer), Point.CODEC.decode(buffer),
                        Wire.readList(buffer, Target.CODEC), buffer.readVarInt()));

        public QuestPin {
            java.util.Objects.requireNonNull(source, "source");
            java.util.Objects.requireNonNull(origin, "origin");
            java.util.Objects.requireNonNull(title, "title");
            java.util.Objects.requireNonNull(village, "village");
            java.util.Objects.requireNonNull(giver, "giver");
            java.util.Objects.requireNonNull(giverAt, "giverAt");
            targets = List.copyOf(targets);
        }

        /** Whether it is only offered (not taken yet). */
        public boolean offered() {
            return id == 0;
        }

        /** Where a march to it heads: its most pressing target, or the giver. */
        public Point goal() {
            return targets.isEmpty() ? giverAt : targets.getFirst().at();
        }
    }

    /**
     * Someone (or somewhere) a mission sends the player to.
     *
     * @param settle  whether it is the giver, to settle it with (else someone to hear out)
     * @param who     their name; a place's own name, if it has one (a village's)
     * @param seen    whether {@code at} is where their body stands now (else their village's center); a place is always seen
     * @param place   the kind of place it is ({@code hideout}, {@code cache}, decision missoes §11); empty for a person
     */
    public record Target(boolean settle, String who, Point at, boolean seen, String place) {

        static final StreamCodec<FriendlyByteBuf, Target> CODEC = StreamCodec.of(
                (buffer, target) -> {
                    buffer.writeBoolean(target.settle());
                    buffer.writeUtf(target.who(), Wire.MAX_STRING);
                    Point.CODEC.encode(buffer, target.at());
                    buffer.writeBoolean(target.seen());
                    buffer.writeUtf(target.place(), Wire.MAX_STRING);
                },
                buffer -> new Target(buffer.readBoolean(), Wire.readString(buffer), Point.CODEC.decode(buffer), buffer.readBoolean(),
                        Wire.readString(buffer)));

        public Target {
            java.util.Objects.requireNonNull(who, "who");
            java.util.Objects.requireNonNull(at, "at");
            java.util.Objects.requireNonNull(place, "place");
        }

        /** Someone to see. */
        public Target(boolean settle, String who, Point at, boolean seen) {
            this(settle, who, at, seen, "");
        }

        /** Whether it is a place (a hideout, a spot in the wilds), not a person. */
        public boolean isPlace() {
            return !place.isEmpty();
        }
    }

    /**
     * Someone moving on the map by a kind of their own (decision mapa-do-reino, «Grupos no mapa»):
     * the wire for what is not a village, a caravan or a player (bandits, a war band, an army). The
     * client draws it by its kind's look; an unknown kind gets a plain one.
     *
     * @param kind   its kind ({@code bandits}, {@code army}): look, layer, words
     * @param name   what its plate says
     * @param detail one more line for its tooltip (where it heads, how many), or empty
     */
    public record Party(String kind, String name, int x, int z, String detail) {

        static final StreamCodec<FriendlyByteBuf, Party> CODEC = StreamCodec.of(
                (buffer, party) -> {
                    buffer.writeUtf(party.kind(), Wire.MAX_STRING);
                    buffer.writeUtf(party.name(), Wire.MAX_STRING);
                    buffer.writeInt(party.x());
                    buffer.writeInt(party.z());
                    buffer.writeUtf(party.detail(), Wire.MAX_STRING);
                },
                buffer -> new Party(Wire.readString(buffer), Wire.readString(buffer), buffer.readInt(), buffer.readInt(),
                        Wire.readString(buffer)));

        public Party {
            java.util.Objects.requireNonNull(kind, "kind");
            java.util.Objects.requireNonNull(name, "name");
            java.util.Objects.requireNonNull(detail, "detail");
        }
    }

    /** No village's land reaches this far; a bad packet cannot ask the client to draw half the world. */
    static final int MAX_RADIUS = 512;

    public static final Type<KingdomMap> TYPE = new Type<>(ProtocolVersion.channel("kingdom_map"));

    public static final StreamCodec<FriendlyByteBuf, KingdomMap> CODEC = StreamCodec.of(
            (buffer, map) -> {
                Wire.writeList(buffer, map.places(), Place.CODEC);
                Wire.writeList(buffer, map.realms(), Realm.CODEC);
                Wire.writeList(buffer, map.roads(), Line.CODEC);
                Wire.writeList(buffer, map.trade(), TradeRoute.CODEC);
                Wire.writeList(buffer, map.players(), Mark.CODEC);
                buffer.writeBoolean(map.bed().isPresent());
                map.bed().ifPresent(bed -> Mark.CODEC.encode(buffer, bed));
                buffer.writeUtf(map.home(), Wire.MAX_STRING);
                Wire.writeList(buffer, map.quests(), QuestPin.CODEC);
                Wire.writeList(buffer, map.parties(), Party.CODEC);
            },
            buffer -> new KingdomMap(Wire.readList(buffer, Place.CODEC), Wire.readList(buffer, Realm.CODEC),
                    Wire.readList(buffer, Line.CODEC), Wire.readList(buffer, TradeRoute.CODEC),
                    Wire.readList(buffer, Mark.CODEC),
                    buffer.readBoolean() ? Optional.of(Mark.CODEC.decode(buffer)) : Optional.empty(),
                    Wire.readString(buffer), Wire.readList(buffer, QuestPin.CODEC), Wire.readList(buffer, Party.CODEC)));

    @Override
    public Type<KingdomMap> type() {
        return TYPE;
    }
}
