package com.devscafe.citymustgrow.protocol;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the plan of the village the governor stands in, as the Cartographer's Hand
 * shows it (decision mao-do-cartografo): its land's edge, its lots, the zones and roads ordered,
 * the pin, what may be pinned, its needs in the order they are weighed and why its works wait.
 * {@code open}: the screen opens (the Hand was used); else it only refreshes the screen if open and
 * the outlines in the world while the Hand is held. {@link #NONE} outside any village one governs.
 *
 * @param verdict the last order's ruling ({@code DONE}, or why it was refused), empty if none
 */
public record HandView(boolean open, boolean inside, String village, int x, int y, int z, List<Edge> edge, List<LotLine> lots,
                       List<ZoneLine> zones, PinLine pin, List<String> pinnable, List<NeedLine> needs, List<RoadLine> roads,
                       List<WhyLine> why, String verdict) implements CustomPacketPayload {

    public static final HandView NONE = new HandView(false, false, "", 0, 0, 0, List.of(), List.of(), List.of(), PinLine.NONE,
            List.of(), List.of(), List.of(), List.of(), "");

    /** A column of the land's edge. */
    public record Edge(int x, int z) {
    }

    /** What a lot holds now; {@code PROPOSED}: where the village would put the pinned building. */
    public enum LotKind { BUILT, UNDERWAY, PLOT, PROPOSED }

    /**
     * A lot: its building, its state, its minimum corner and size; {@code upgrade}, the building it
     * may be ordered improved into (empty if none); {@code demolish}: whether it may be ordered down;
     * {@code ordered}: it is ordered down.
     */
    public record LotLine(String building, LotKind kind, int x, int y, int z, int width, int depth, String upgrade,
                          boolean demolish, boolean ordered) {

        static final StreamCodec<FriendlyByteBuf, LotLine> CODEC = StreamCodec.of(
                (buffer, lot) -> {
                    buffer.writeUtf(lot.building(), Wire.MAX_STRING);
                    buffer.writeVarInt(lot.kind().ordinal());
                    buffer.writeInt(lot.x());
                    buffer.writeInt(lot.y());
                    buffer.writeInt(lot.z());
                    buffer.writeVarInt(lot.width());
                    buffer.writeVarInt(lot.depth());
                    buffer.writeUtf(lot.upgrade(), Wire.MAX_STRING);
                    buffer.writeBoolean(lot.demolish());
                    buffer.writeBoolean(lot.ordered());
                },
                buffer -> new LotLine(Wire.readString(buffer), PlayerSheetView.readEnum(buffer, LotKind.values()), buffer.readInt(),
                        buffer.readInt(), buffer.readInt(), Math.clamp(buffer.readVarInt(), 1, MAX_SIDE),
                        Math.clamp(buffer.readVarInt(), 1, MAX_SIDE), Wire.readString(buffer), buffer.readBoolean(), buffer.readBoolean()));

        public LotLine {
            Objects.requireNonNull(building, "building");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(upgrade, "upgrade");
        }

        public boolean contains(int px, int pz) {
            return px >= x && px < x + width && pz >= z && pz < z + depth;
        }
    }

    /** The kinds of zone, as the core names them, in its order. */
    public enum ZoneKind { RESIDENTIAL, FARMLAND, WORKSHOP, KEEP_CLEAR }

    /** A zone: its kind and corners (both inside). */
    public record ZoneLine(ZoneKind kind, int minX, int minZ, int maxX, int maxZ) {

        static final StreamCodec<FriendlyByteBuf, ZoneLine> CODEC = StreamCodec.of(
                (buffer, zone) -> {
                    buffer.writeVarInt(zone.kind().ordinal());
                    buffer.writeInt(zone.minX());
                    buffer.writeInt(zone.minZ());
                    buffer.writeInt(zone.maxX());
                    buffer.writeInt(zone.maxZ());
                },
                buffer -> {
                    var kind = PlayerSheetView.readEnum(buffer, ZoneKind.values());
                    int minX = buffer.readInt();
                    int minZ = buffer.readInt();
                    return new ZoneLine(kind, minX, minZ, Math.clamp(buffer.readInt(), minX, minX + MAX_ZONE),
                            Math.clamp(buffer.readInt(), minZ, minZ + MAX_ZONE));
                });

        public ZoneLine {
            Objects.requireNonNull(kind, "kind");
        }

        public boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    /**
     * The pinned building, empty {@code building} if none; {@code spot}: where it was pointed at
     * ({@code x}, {@code z}); {@code upgrade}: an improvement of the building on the lot at
     * ({@code lotX}, {@code lotZ}); {@code waiting}: the growth does not allow it now.
     */
    public record PinLine(String building, boolean spot, int x, int z, boolean upgrade, int lotX, int lotZ, boolean waiting) {

        public static final PinLine NONE = new PinLine("", false, 0, 0, false, 0, 0, false);

        static final StreamCodec<FriendlyByteBuf, PinLine> CODEC = StreamCodec.of(
                (buffer, pin) -> {
                    buffer.writeUtf(pin.building(), Wire.MAX_STRING);
                    buffer.writeBoolean(pin.spot());
                    buffer.writeInt(pin.x());
                    buffer.writeInt(pin.z());
                    buffer.writeBoolean(pin.upgrade());
                    buffer.writeInt(pin.lotX());
                    buffer.writeInt(pin.lotZ());
                    buffer.writeBoolean(pin.waiting());
                },
                buffer -> new PinLine(Wire.readString(buffer), buffer.readBoolean(), buffer.readInt(), buffer.readInt(),
                        buffer.readBoolean(), buffer.readInt(), buffer.readInt(), buffer.readBoolean()));

        public PinLine {
            Objects.requireNonNull(building, "building");
        }

        public boolean pinned() {
            return !building.isEmpty();
        }
    }

    /** A need: its id, whether it presses with a building for an answer, and that first answer (empty if none). */
    public record NeedLine(String need, boolean wanted, String answer) {

        static final StreamCodec<FriendlyByteBuf, NeedLine> CODEC = StreamCodec.of(
                (buffer, line) -> {
                    buffer.writeUtf(line.need(), Wire.MAX_STRING);
                    buffer.writeBoolean(line.wanted());
                    buffer.writeUtf(line.answer(), Wire.MAX_STRING);
                },
                buffer -> new NeedLine(Wire.readString(buffer), buffer.readBoolean(), Wire.readString(buffer)));

        public NeedLine {
            Objects.requireNonNull(need, "need");
            Objects.requireNonNull(answer, "answer");
        }
    }

    /** A road ordered: its ends and how far it is laid, in percent. */
    public record RoadLine(int fromX, int fromZ, int toX, int toZ, int percent) {

        static final StreamCodec<FriendlyByteBuf, RoadLine> CODEC = StreamCodec.of(
                (buffer, road) -> {
                    buffer.writeInt(road.fromX());
                    buffer.writeInt(road.fromZ());
                    buffer.writeInt(road.toX());
                    buffer.writeInt(road.toZ());
                    buffer.writeVarInt(road.percent());
                },
                buffer -> new RoadLine(buffer.readInt(), buffer.readInt(), buffer.readInt(), buffer.readInt(),
                        Math.clamp(buffer.readVarInt(), 0, 100)));
    }

    /** One try of the village's last decision: the building and its outcome ({@code started}, {@code no_room}...). */
    public record WhyLine(String building, String outcome) {

        static final StreamCodec<FriendlyByteBuf, WhyLine> CODEC = StreamCodec.of(
                (buffer, line) -> {
                    buffer.writeUtf(line.building(), Wire.MAX_STRING);
                    buffer.writeUtf(line.outcome(), Wire.MAX_STRING);
                },
                buffer -> new WhyLine(Wire.readString(buffer), Wire.readString(buffer)));

        public WhyLine {
            Objects.requireNonNull(building, "building");
            Objects.requireNonNull(outcome, "outcome");
        }
    }

    /** No lot is wider than this. */
    static final int MAX_SIDE = 64;
    /** No zone is wider than this. */
    static final int MAX_ZONE = 128;
    /** The edge of the widest land, with room to spare. */
    static final int MAX_EDGE = 4096;
    /** No land reaches this far from its center. */
    static final int MAX_REACH = 256;

    public static final Type<HandView> TYPE = new Type<>(ProtocolVersion.channel("hand_view"));

    public static final StreamCodec<FriendlyByteBuf, HandView> CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeBoolean(view.open());
                buffer.writeBoolean(view.inside());
                buffer.writeUtf(view.village(), Wire.MAX_STRING);
                buffer.writeInt(view.x());
                buffer.writeInt(view.y());
                buffer.writeInt(view.z());
                writeEdge(buffer, view);
                Wire.writeList(buffer, view.lots(), LotLine.CODEC);
                Wire.writeList(buffer, view.zones(), ZoneLine.CODEC);
                PinLine.CODEC.encode(buffer, view.pin());
                Wire.writeList(buffer, view.pinnable(), Wire.STRING);
                Wire.writeList(buffer, view.needs(), NeedLine.CODEC);
                Wire.writeList(buffer, view.roads(), RoadLine.CODEC);
                Wire.writeList(buffer, view.why(), WhyLine.CODEC);
                buffer.writeUtf(view.verdict(), Wire.MAX_STRING);
            },
            buffer -> {
                boolean open = buffer.readBoolean();
                boolean inside = buffer.readBoolean();
                String village = Wire.readString(buffer);
                int x = buffer.readInt();
                int y = buffer.readInt();
                int z = buffer.readInt();
                return new HandView(open, inside, village, x, y, z, readEdge(buffer, x, z), Wire.readList(buffer, LotLine.CODEC),
                        Wire.readList(buffer, ZoneLine.CODEC), PinLine.CODEC.decode(buffer), Wire.readList(buffer, Wire.STRING),
                        Wire.readList(buffer, NeedLine.CODEC), Wire.readList(buffer, RoadLine.CODEC),
                        Wire.readList(buffer, WhyLine.CODEC), Wire.readString(buffer));
            });

    public HandView {
        Objects.requireNonNull(village, "village");
        Objects.requireNonNull(pin, "pin");
        Objects.requireNonNull(verdict, "verdict");
        edge = List.copyOf(edge);
        lots = List.copyOf(lots);
        zones = List.copyOf(zones);
        pinnable = List.copyOf(pinnable);
        needs = List.copyOf(needs);
        roads = List.copyOf(roads);
        why = List.copyOf(why);
    }

    /** The same plan, opening the screen or not. */
    public HandView opening(boolean opens) {
        return new HandView(opens, inside, village, x, y, z, edge, lots, zones, pin, pinnable, needs, roads, why, verdict);
    }

    /** The same plan with the last order's ruling. */
    public HandView ruled(String ruling) {
        return new HandView(open, inside, village, x, y, z, edge, lots, zones, pin, pinnable, needs, roads, why, ruling);
    }

    /** The edge goes as offsets from the center, two shorts a column: a land has many hundreds. */
    private static void writeEdge(FriendlyByteBuf buffer, HandView view) {
        var near = view.edge().stream()
                .filter(column -> Math.abs(column.x() - view.x()) <= MAX_REACH && Math.abs(column.z() - view.z()) <= MAX_REACH)
                .limit(MAX_EDGE)
                .toList();
        buffer.writeVarInt(near.size());
        near.forEach(column -> {
            buffer.writeShort(column.x() - view.x());
            buffer.writeShort(column.z() - view.z());
        });
    }

    private static List<Edge> readEdge(FriendlyByteBuf buffer, int x, int z) {
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_EDGE) {
            throw new IllegalArgumentException("edge too long on the wire: " + size);
        }
        var edge = new ArrayList<Edge>(size);
        for (int i = 0; i < size; i++) {
            edge.add(new Edge(x + Math.clamp(buffer.readShort(), -MAX_REACH, MAX_REACH),
                    z + Math.clamp(buffer.readShort(), -MAX_REACH, MAX_REACH)));
        }
        return List.copyOf(edge);
    }

    @Override
    public Type<HandView> type() {
        return TYPE;
    }
}
