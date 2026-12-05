package com.devscafe.citymustgrow.protocol;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the requests screen of a villager, as it stands right now (sent when it opens
 * and again after every action), or {@link #CLOSED}. Ids and numbers, not text. The client only
 * shows it and sends {@link RequestAction}s; the server decides everything.
 *
 * @param profession the villager's profession id
 * @param level      the villager's level, 1 to 5
 * @param anchor     where the villager is: the screen closes when the player walks {@code reach} blocks away
 * @param purse      emeralds the player carries
 * @param options    what the villager makes, each with what it costs at every grade
 * @param rare       the rare enchantments that can be added
 * @param deliveries what the player has waiting with this villager
 * @param limits     the queue and the weekly caps
 * @param notice     the outcome of the player's last action, {@link Notice#NONE} if none
 */
public record RequestState(boolean open, String profession, int level, MarketOffer.Anchor anchor, long purse,
                           List<Option> options, List<Rare> rare, List<Delivery> deliveries, Limits limits,
                           Notice notice) implements CustomPacketPayload {

    public static final RequestState CLOSED = new RequestState(false, "", 1, new MarketOffer.Anchor(0, 0, 0, 0), 0,
            List.of(), List.of(), List.of(), new Limits(0, 0, 0, 0, 0, 0), Notice.NONE);

    /** One material of an option: what it needs and how much the player carries (plain stacks only). */
    public record Material(String item, int need, long held) {

        static final StreamCodec<FriendlyByteBuf, Material> CODEC = StreamCodec.of(
                (buffer, material) -> {
                    buffer.writeUtf(material.item(), Wire.MAX_STRING);
                    buffer.writeVarInt(material.need());
                    buffer.writeVarLong(material.held());
                },
                buffer -> new Material(Wire.readString(buffer), buffer.readVarInt(), buffer.readVarLong()));
    }

    /** One grade of an option: the enchantment levels it rolls in and what it costs in emeralds. */
    public record Grade(int minLevels, int maxLevels, long fee) {

        static final StreamCodec<FriendlyByteBuf, Grade> CODEC = StreamCodec.of(
                (buffer, grade) -> {
                    buffer.writeVarInt(grade.minLevels());
                    buffer.writeVarInt(grade.maxLevels());
                    buffer.writeVarLong(grade.fee());
                },
                buffer -> new Grade(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarLong()));
    }

    /** What the villager makes: the item, the villager level it needs ({@code locked} if this one has not), the materials and the grades. */
    public record Option(String item, int minLevel, boolean locked, List<Material> materials, List<Grade> grades) {

        public Option {
            materials = List.copyOf(materials);
            grades = List.copyOf(grades);
        }

        static final StreamCodec<FriendlyByteBuf, Option> CODEC = StreamCodec.of(
                (buffer, option) -> {
                    buffer.writeUtf(option.item(), Wire.MAX_STRING);
                    buffer.writeVarInt(option.minLevel());
                    buffer.writeBoolean(option.locked());
                    Wire.writeList(buffer, option.materials(), Material.CODEC);
                    Wire.writeList(buffer, option.grades(), Grade.CODEC);
                },
                buffer -> new Option(Wire.readString(buffer), buffer.readVarInt(), buffer.readBoolean(),
                        Wire.readList(buffer, Material.CODEC), Wire.readList(buffer, Grade.CODEC)));
    }

    /** A rare enchantment: its villager level ({@code locked} if this villager has not), the levels it comes at and the extra emeralds. */
    public record Rare(String enchantment, int minLevel, boolean locked, int level, long surcharge) {

        static final StreamCodec<FriendlyByteBuf, Rare> CODEC = StreamCodec.of(
                (buffer, rare) -> {
                    buffer.writeUtf(rare.enchantment(), Wire.MAX_STRING);
                    buffer.writeVarInt(rare.minLevel());
                    buffer.writeBoolean(rare.locked());
                    buffer.writeVarInt(rare.level());
                    buffer.writeVarLong(rare.surcharge());
                },
                buffer -> new Rare(Wire.readString(buffer), buffer.readVarInt(), buffer.readBoolean(), buffer.readVarInt(),
                        buffer.readVarLong()));
    }

    /** A request placed: ready to collect when {@code readyIn} is 0, else that many ticks to go. */
    public record Delivery(long id, String item, int levels, String rare, long readyIn) {

        static final StreamCodec<FriendlyByteBuf, Delivery> CODEC = StreamCodec.of(
                (buffer, delivery) -> {
                    buffer.writeVarLong(delivery.id());
                    buffer.writeUtf(delivery.item(), Wire.MAX_STRING);
                    buffer.writeVarInt(delivery.levels());
                    buffer.writeUtf(delivery.rare(), Wire.MAX_STRING);
                    buffer.writeVarLong(delivery.readyIn());
                },
                buffer -> new Delivery(buffer.readVarLong(), Wire.readString(buffer), buffer.readVarInt(),
                        Wire.readString(buffer), buffer.readVarLong()));

        public boolean ready() {
            return readyIn <= 0;
        }
    }

    /** How full the villager's queue is, and the weekly uses against the caps (villager, then player). */
    public record Limits(int queueUsed, int queueCap, int villagerWeekUsed, int villagerWeekCap, int playerWeekUsed,
                         int playerWeekCap) {

        static final StreamCodec<FriendlyByteBuf, Limits> CODEC = StreamCodec.of(
                (buffer, limits) -> {
                    buffer.writeVarInt(limits.queueUsed());
                    buffer.writeVarInt(limits.queueCap());
                    buffer.writeVarInt(limits.villagerWeekUsed());
                    buffer.writeVarInt(limits.villagerWeekCap());
                    buffer.writeVarInt(limits.playerWeekUsed());
                    buffer.writeVarInt(limits.playerWeekCap());
                },
                buffer -> new Limits(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readVarInt()));
    }

    /**
     * What came of the player's last action: a translation key ({@code citymustgrow.requests.placed},
     * {@code citymustgrow.requests.refused.queue_full}...), the item and a number (the fee, or the levels).
     */
    public record Notice(String key, String item, long number) {

        public static final Notice NONE = new Notice("", "", 0);

        static final StreamCodec<FriendlyByteBuf, Notice> CODEC = StreamCodec.of(
                (buffer, notice) -> {
                    buffer.writeUtf(notice.key(), Wire.MAX_STRING);
                    buffer.writeUtf(notice.item(), Wire.MAX_STRING);
                    buffer.writeVarLong(notice.number());
                },
                buffer -> new Notice(Wire.readString(buffer), Wire.readString(buffer), buffer.readVarLong()));

        public boolean present() {
            return !key.isEmpty();
        }

        /** Refusals have no number; successes do. */
        public boolean done() {
            return !key.contains(".refused.");
        }
    }

    public static final Type<RequestState> TYPE = new Type<>(ProtocolVersion.channel("requests"));

    public static final StreamCodec<FriendlyByteBuf, RequestState> CODEC = StreamCodec.of(
            (buffer, state) -> {
                buffer.writeBoolean(state.open());
                buffer.writeUtf(state.profession(), Wire.MAX_STRING);
                buffer.writeVarInt(state.level());
                MarketOffer.Anchor.CODEC.encode(buffer, state.anchor());
                buffer.writeVarLong(state.purse());
                Wire.writeList(buffer, state.options(), Option.CODEC);
                Wire.writeList(buffer, state.rare(), Rare.CODEC);
                Wire.writeList(buffer, state.deliveries(), Delivery.CODEC);
                Limits.CODEC.encode(buffer, state.limits());
                Notice.CODEC.encode(buffer, state.notice());
            },
            buffer -> new RequestState(buffer.readBoolean(), Wire.readString(buffer), buffer.readVarInt(),
                    MarketOffer.Anchor.CODEC.decode(buffer), buffer.readVarLong(), Wire.readList(buffer, Option.CODEC),
                    Wire.readList(buffer, Rare.CODEC), Wire.readList(buffer, Delivery.CODEC), Limits.CODEC.decode(buffer),
                    Notice.CODEC.decode(buffer)));

    public RequestState {
        options = List.copyOf(options);
        rare = List.copyOf(rare);
        deliveries = List.copyOf(deliveries);
    }

    @Override
    public Type<RequestState> type() {
        return TYPE;
    }
}
