package com.devscafe.citymustgrow.protocol;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: a village market the player has open, as it stands right now (sent when it
 * opens and again after every order), or {@link #CLOSED} when it closes. Ids and numbers, not
 * text: the client names things in the player's language. The client only shows it and sends
 * {@link MarketOrder}s; the server decides every trade.
 *
 * @param stall    the profession whose stall (job site) the player used, empty when opened elsewhere
 * @param anchor   where the market is: the screen closes when the player walks {@code reach} blocks away
 * @param treasury emeralds the village has to pay with
 * @param bonus    the player's price bonus with the village, in basis points
 * @param purse    emeralds the player carries
 * @param notice   the outcome of the player's last order, {@link Notice#NONE} if none
 */
public record MarketOffer(boolean open, String village, String stall, Anchor anchor, long treasury, int bonus,
                          long purse, List<Good> goods, Notice notice) implements CustomPacketPayload {

    public static final MarketOffer CLOSED = new MarketOffer(false, "", "", new Anchor(0, 0, 0, 0), 0, 0, 0, List.of(),
            Notice.NONE);

    /** Why a good costs what it costs here today. */
    public enum Mood {
        /** Near its usual price. */
        USUAL,
        /** The village needs it (a building, food for the coming days): it pays more and sells it dearer. */
        WANTED,
        /** The village has little of it: dearer. */
        SCARCE,
        /** The village has plenty of it: cheaper. */
        PLENTY;

        private static final Mood[] ALL = values();

        static Mood of(int ordinal) {
            return ordinal >= 0 && ordinal < ALL.length ? ALL[ordinal] : USUAL;
        }
    }

    /**
     * How much the village cares for a good the player sells it, shown in colour: what it lacks for
     * the building it is saving up for (yellow), food (green, always), rare and valuable goods (blue).
     */
    public enum Interest {
        NONE,
        BUILDING,
        FOOD,
        RARE;

        private static final Interest[] ALL = values();

        static Interest of(int ordinal) {
            return ordinal >= 0 && ordinal < ALL.length ? ALL[ordinal] : NONE;
        }
    }

    /** A point and a distance: the market's place, and how far from it the player may trade. */
    public record Anchor(double x, double y, double z, double reach) {

        static final StreamCodec<FriendlyByteBuf, Anchor> CODEC = StreamCodec.of(
                (buffer, anchor) -> {
                    buffer.writeDouble(anchor.x());
                    buffer.writeDouble(anchor.y());
                    buffer.writeDouble(anchor.z());
                    buffer.writeDouble(anchor.reach());
                },
                buffer -> new Anchor(buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble()));

        public boolean reaches(double px, double py, double pz) {
            double dx = px - x;
            double dy = py - y;
            double dz = pz - z;
            return dx * dx + dy * dy + dz * dz <= reach * reach;
        }
    }

    /**
     * One good: the village's stock and what the player holds of it, its price per unit (in
     * thousandths of an emerald), what one stack ({@code lot}) would fetch, what buying {@code buyLot}
     * (0 when the village has none to spare) would cost, why it costs that, whether it is a good of
     * the stall the market was opened at, how many units the village asks for (its works, its
     * food: 0 if none), how much it cares for the good and the reputation selling it earns, in
     * percent of the usual (100 = usual, 300 = three times), and what the price comes from (R4.8):
     * the good's base price (thousandths), the stock the village aims at today ({@code target}) and
     * the one it aims at without its works and food days ({@code usualTarget}): the difference is
     * what its needs add, and why it pays more.
     */
    public record Good(String item, long stock, long held, long milliPrice, long lot, long sellValue, long buyLot,
                       long buyCost, Mood mood, boolean featured, long wanted, Interest interest, int standingPercent,
                       long milliBase, long target, long usualTarget) {

        public Good(String item, long stock, long held, long milliPrice, long lot, long sellValue, long buyLot,
                    long buyCost, Mood mood, boolean featured, long wanted) {
            this(item, stock, held, milliPrice, lot, sellValue, buyLot, buyCost, mood, featured, wanted, Interest.NONE, 100,
                    milliPrice, 0, 0);
        }

        static final StreamCodec<FriendlyByteBuf, Good> CODEC = StreamCodec.of(
                (buffer, good) -> {
                    buffer.writeUtf(good.item(), Wire.MAX_STRING);
                    buffer.writeVarLong(good.stock());
                    buffer.writeVarLong(good.held());
                    buffer.writeVarLong(good.milliPrice());
                    buffer.writeVarLong(good.lot());
                    buffer.writeVarLong(good.sellValue());
                    buffer.writeVarLong(good.buyLot());
                    buffer.writeVarLong(good.buyCost());
                    buffer.writeVarInt(good.mood().ordinal());
                    buffer.writeBoolean(good.featured());
                    buffer.writeVarLong(good.wanted());
                    buffer.writeVarInt(good.interest().ordinal());
                    buffer.writeVarInt(good.standingPercent());
                    buffer.writeVarLong(good.milliBase());
                    buffer.writeVarLong(good.target());
                    buffer.writeVarLong(good.usualTarget());
                },
                buffer -> new Good(Wire.readString(buffer), buffer.readVarLong(), buffer.readVarLong(),
                        buffer.readVarLong(), buffer.readVarLong(), buffer.readVarLong(), buffer.readVarLong(),
                        buffer.readVarLong(), Mood.of(buffer.readVarInt()), buffer.readBoolean(), buffer.readVarLong(),
                        Interest.of(buffer.readVarInt()), buffer.readVarInt(), buffer.readVarLong(), buffer.readVarLong(),
                        buffer.readVarLong()));
    }

    /**
     * What came of the player's last order: a translation key ({@code citymustgrow.market.sold},
     * {@code citymustgrow.market.refused.out_of_stock}...), the item, and the quantity and emeralds of the deal.
     */
    public record Notice(String key, String item, long quantity, long emeralds) {

        public static final Notice NONE = new Notice("", "", 0, 0);

        static final StreamCodec<FriendlyByteBuf, Notice> CODEC = StreamCodec.of(
                (buffer, notice) -> {
                    buffer.writeUtf(notice.key(), Wire.MAX_STRING);
                    buffer.writeUtf(notice.item(), Wire.MAX_STRING);
                    buffer.writeVarLong(notice.quantity());
                    buffer.writeVarLong(notice.emeralds());
                },
                buffer -> new Notice(Wire.readString(buffer), Wire.readString(buffer), buffer.readVarLong(),
                        buffer.readVarLong()));

        public boolean present() {
            return !key.isEmpty();
        }
    }

    public static final Type<MarketOffer> TYPE = new Type<>(ProtocolVersion.channel("market"));

    public static final StreamCodec<FriendlyByteBuf, MarketOffer> CODEC = StreamCodec.of(
            (buffer, offer) -> {
                buffer.writeBoolean(offer.open());
                buffer.writeUtf(offer.village(), Wire.MAX_STRING);
                buffer.writeUtf(offer.stall(), Wire.MAX_STRING);
                Anchor.CODEC.encode(buffer, offer.anchor());
                buffer.writeVarLong(offer.treasury());
                buffer.writeVarInt(offer.bonus());
                buffer.writeVarLong(offer.purse());
                Wire.writeList(buffer, offer.goods(), Good.CODEC);
                Notice.CODEC.encode(buffer, offer.notice());
            },
            buffer -> new MarketOffer(buffer.readBoolean(), Wire.readString(buffer), Wire.readString(buffer),
                    Anchor.CODEC.decode(buffer), buffer.readVarLong(), buffer.readVarInt(), buffer.readVarLong(),
                    Wire.readList(buffer, Good.CODEC), Notice.CODEC.decode(buffer)));

    public MarketOffer {
        goods = List.copyOf(goods);
    }

    @Override
    public Type<MarketOffer> type() {
        return TYPE;
    }
}
