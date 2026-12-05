package com.devscafe.citymustgrow.protocol;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, while the player shows build zones ({@link BuildZonesWatch}): the land of the
 * village they stand in, to outline in the world. {@link #NONE} outside any village.
 *
 * @param x      the village center
 * @param radius how far from the center the village may build
 * @param zones  its lots: built, being built, set aside
 */
public record BuildZones(boolean inside, int x, int y, int z, int radius, List<Zone> zones)
        implements CustomPacketPayload {

    public static final BuildZones NONE = new BuildZones(false, 0, 0, 0, 0, List.of());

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
    static final int MAX_RADIUS = 128;

    public static final Type<BuildZones> TYPE = new Type<>(ProtocolVersion.channel("build_zones"));

    public static final StreamCodec<FriendlyByteBuf, BuildZones> CODEC = StreamCodec.of(
            (buffer, zones) -> {
                buffer.writeBoolean(zones.inside());
                buffer.writeInt(zones.x());
                buffer.writeInt(zones.y());
                buffer.writeInt(zones.z());
                buffer.writeVarInt(zones.radius());
                Wire.writeList(buffer, zones.zones(), Zone.CODEC);
            },
            buffer -> new BuildZones(buffer.readBoolean(), buffer.readInt(), buffer.readInt(), buffer.readInt(),
                    Math.clamp(buffer.readVarInt(), 0, MAX_RADIUS), Wire.readList(buffer, Zone.CODEC)));

    public BuildZones {
        zones = List.copyOf(zones);
    }

    @Override
    public Type<BuildZones> type() {
        return TYPE;
    }
}
