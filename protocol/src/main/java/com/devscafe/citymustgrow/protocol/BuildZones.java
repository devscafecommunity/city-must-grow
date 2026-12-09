package com.devscafe.citymustgrow.protocol;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, while the player shows build zones ({@link BuildZonesWatch}): the land of the
 * village they stand in, to outline in the world. {@link #NONE} outside any village.
 *
 * @param x     the village center
 * @param edge  the columns along the edge of the land the village may build on: it follows the
 *              village's shape, further out wherever the village has built
 * @param zones its lots: built, being built, set aside
 */
public record BuildZones(boolean inside, int x, int y, int z, List<Edge> edge, List<Zone> zones)
        implements CustomPacketPayload {

    public static final BuildZones NONE = new BuildZones(false, 0, 0, 0, List.of(), List.of());

    /** A column of the land's edge. */
    public record Edge(int x, int z) {
    }

    public enum Kind {
        /** A finished building. */
        BUILT,
        /** The building under construction. */
        UNDERWAY,
        /** Land set aside for a building to come (the town hall's plot). */
        PLOT;

        private static final Kind[] ALL = values();

        static Kind of(int ordinal) {
            return ordinal >= 0 && ordinal < ALL.length ? ALL[ordinal] : BUILT;
        }
    }

    /** A lot: its minimum corner at ground level and its size. */
    public record Zone(Kind kind, int x, int y, int z, int width, int depth) {

        static final StreamCodec<FriendlyByteBuf, Zone> CODEC = StreamCodec.of(
                (buffer, zone) -> {
                    buffer.writeVarInt(zone.kind().ordinal());
                    buffer.writeInt(zone.x());
                    buffer.writeInt(zone.y());
                    buffer.writeInt(zone.z());
                    buffer.writeVarInt(zone.width());
                    buffer.writeVarInt(zone.depth());
                },
                buffer -> new Zone(Kind.of(buffer.readVarInt()), buffer.readInt(), buffer.readInt(), buffer.readInt(),
                        Math.clamp(buffer.readVarInt(), 1, MAX_SIDE), Math.clamp(buffer.readVarInt(), 1, MAX_SIDE)));
    }

    /** No lot is wider than this; a bad packet cannot ask the client to outline half the world. */
    static final int MAX_SIDE = 64;
    /** The edge of the widest land, with room to spare; columns past it are not sent. */
    static final int MAX_EDGE = 4096;
    /** No land reaches this far from its center. */
    static final int MAX_REACH = 256;

    public static final Type<BuildZones> TYPE = new Type<>(ProtocolVersion.channel("build_zones"));

    public static final StreamCodec<FriendlyByteBuf, BuildZones> CODEC = StreamCodec.of(
            (buffer, zones) -> {
                buffer.writeBoolean(zones.inside());
                buffer.writeInt(zones.x());
                buffer.writeInt(zones.y());
                buffer.writeInt(zones.z());
                writeEdge(buffer, zones);
                Wire.writeList(buffer, zones.zones(), Zone.CODEC);
            },
            buffer -> {
                boolean inside = buffer.readBoolean();
                int x = buffer.readInt();
                int y = buffer.readInt();
                int z = buffer.readInt();
                return new BuildZones(inside, x, y, z, readEdge(buffer, x, z), Wire.readList(buffer, Zone.CODEC));
            });

    public BuildZones {
        edge = List.copyOf(edge);
        zones = List.copyOf(zones);
    }

    /** The edge goes as offsets from the center, two shorts a column: a land has many hundreds. */
    private static void writeEdge(FriendlyByteBuf buffer, BuildZones zones) {
        var near = zones.edge().stream()
                .filter(column -> Math.abs(column.x() - zones.x()) <= MAX_REACH && Math.abs(column.z() - zones.z()) <= MAX_REACH)
                .limit(MAX_EDGE)
                .toList();
        buffer.writeVarInt(near.size());
        near.forEach(column -> {
            buffer.writeShort(column.x() - zones.x());
            buffer.writeShort(column.z() - zones.z());
        });
    }

    private static List<Edge> readEdge(FriendlyByteBuf buffer, int x, int z) {
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_EDGE) {
            throw new IllegalArgumentException("edge too long on the wire: " + size);
        }
        var edge = new java.util.ArrayList<Edge>(size);
        for (int i = 0; i < size; i++) {
            edge.add(new Edge(x + Math.clamp(buffer.readShort(), -MAX_REACH, MAX_REACH),
                    z + Math.clamp(buffer.readShort(), -MAX_REACH, MAX_REACH)));
        }
        return List.copyOf(edge);
    }

    @Override
    public Type<BuildZones> type() {
        return TYPE;
    }
}
