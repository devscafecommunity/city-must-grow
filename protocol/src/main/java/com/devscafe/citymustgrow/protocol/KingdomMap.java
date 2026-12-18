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
 * player's bed and the village they call home.
 *
 * @param places  the villages of this dimension
 * @param realms  the kingdoms the places belong to
 * @param roads   the roads between villages, as lines of turning points
 * @param trade   the trade routes walked now, each with where its caravan is
 * @param players the other players of this dimension
 * @param bed     where the player respawns, if in this dimension
 * @param home    the village the player calls home (married into, or set), or empty
 */
public record KingdomMap(List<Place> places, List<Realm> realms, List<Line> roads, List<TradeRoute> trade,
                         List<Mark> players, Optional<Mark> bed, String home) implements CustomPacketPayload {

    public static final KingdomMap EMPTY = new KingdomMap(List.of(), List.of(), List.of(), List.of(), List.of(),
            Optional.empty(), "");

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
            },
            buffer -> new KingdomMap(Wire.readList(buffer, Place.CODEC), Wire.readList(buffer, Realm.CODEC),
                    Wire.readList(buffer, Line.CODEC), Wire.readList(buffer, TradeRoute.CODEC),
                    Wire.readList(buffer, Mark.CODEC),
                    buffer.readBoolean() ? Optional.of(Mark.CODEC.decode(buffer)) : Optional.empty(),
                    Wire.readString(buffer)));

    @Override
    public Type<KingdomMap> type() {
        return TYPE;
    }
}
