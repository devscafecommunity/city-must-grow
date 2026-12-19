package com.devscafe.citymustgrow.protocol;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, when the player uses one of a village's people: who they are. Villagers no
 * longer trade on their own (decision villagers-oficios-e-governacao §6); this is what a use on
 * them opens, always, and their trades open from it (decision missoes §1). Ids and names, not sentences: the client words them in the player's language.
 * Read-only, but for what the player may ask ({@link VillagerAsk}).
 *
 * @param entity     the entity id, to ask by
 * @param name       the person's name (the census's, or the entity's own)
 * @param village    the village they are of; empty for none
 * @param profession the vanilla profession id ({@code minecraft:farmer}), empty for none; for one
 *                   serving an office, the office's persona id ({@code citymustgrow:guard})
 * @param level      the vanilla profession level, 1 to 5; 0 for one serving an office
 * @param baby       whether a child
 * @param serving    whether they serve an office (an actor: a guard, a woodcutter...)
 * @param trade      for one serving: the vanilla profession they had and go back to; else empty
 * @param spouse     the spouse's name, empty for none
 * @param parents    the parents' names (none for a newcomer)
 * @param children   how many living children they have
 * @param activity   what they are at ({@code work}, {@code rest}, {@code meet}, {@code idle},
 *                   {@code panic}, {@code play}, {@code serve}...)
 * @param home       whether they have a bed of their own
 * @param requests   whether they make things to order ({@link VillagerAsk.What#REQUESTS})
 * @param anchor     where they are: the card closes when the player walks away
 * @param known      whether the village's census knows them: only then can the player talk with them
 *                   and give them gifts (decision conversas-e-relacoes)
 * @param relation   how they stand with the player, −100 to 100
 * @param band       its band ({@code friendly})
 * @param trades     whether they trade with the player now ({@link VillagerAsk.What#TRADE}): a trade,
 *                   offers, awake, and the server's {@code trading.vanilla} on
 * @param temper     their temper ({@code core.social.Temper}: {@code cheerful}...), empty for one the
 *                   census does not know
 * @param quests     the missions about them (decision missoes): what they offer, the player's missions
 *                   with a step waiting on them, and those to settle with them
 * @param face       their face, as they look in the world
 * @param gear       what they wear and ride (the card shows them whole, in 3D)
 */
public record VillagerCard(int entity, String name, String village, String profession, int level, boolean baby,
                           boolean serving, String trade, String spouse, List<String> parents, int children,
                           String activity, boolean home, boolean requests, MarketOffer.Anchor anchor, boolean known,
                           int relation, String band, boolean trades, String temper,
                           List<QuestView> quests, Face face, Gear gear)
        implements CustomPacketPayload {

    public static final Type<VillagerCard> TYPE = new Type<>(ProtocolVersion.channel("villager_card"));

    private static final StreamCodec<FriendlyByteBuf, String> TEXT = StreamCodec.of(
            (buffer, text) -> buffer.writeUtf(text, Wire.MAX_STRING), Wire::readString);

    public static final StreamCodec<FriendlyByteBuf, VillagerCard> CODEC = StreamCodec.of(
            (buffer, card) -> {
                buffer.writeVarInt(card.entity());
                buffer.writeUtf(card.name(), Wire.MAX_STRING);
                buffer.writeUtf(card.village(), Wire.MAX_STRING);
                buffer.writeUtf(card.profession(), Wire.MAX_STRING);
                buffer.writeVarInt(card.level());
                buffer.writeBoolean(card.baby());
                buffer.writeBoolean(card.serving());
                buffer.writeUtf(card.trade(), Wire.MAX_STRING);
                buffer.writeUtf(card.spouse(), Wire.MAX_STRING);
                Wire.writeList(buffer, card.parents(), TEXT);
                buffer.writeVarInt(card.children());
                buffer.writeUtf(card.activity(), Wire.MAX_STRING);
                buffer.writeBoolean(card.home());
                buffer.writeBoolean(card.requests());
                MarketOffer.Anchor.CODEC.encode(buffer, card.anchor());
                buffer.writeBoolean(card.known());
                buffer.writeVarInt(card.relation());
                buffer.writeUtf(card.band(), Wire.MAX_STRING);
                buffer.writeBoolean(card.trades());
                buffer.writeUtf(card.temper(), Wire.MAX_STRING);
                Wire.writeList(buffer, card.quests(), QuestView.CODEC);
                Face.CODEC.encode(buffer, card.face());
                Gear.CODEC.encode(buffer, card.gear());
            },
            buffer -> new VillagerCard(buffer.readVarInt(), Wire.readString(buffer), Wire.readString(buffer),
                    Wire.readString(buffer), buffer.readVarInt(), buffer.readBoolean(), buffer.readBoolean(),
                    Wire.readString(buffer), Wire.readString(buffer), Wire.readList(buffer, TEXT), buffer.readVarInt(),
                    Wire.readString(buffer), buffer.readBoolean(), buffer.readBoolean(), MarketOffer.Anchor.CODEC.decode(buffer),
                    buffer.readBoolean(), buffer.readVarInt(), Wire.readString(buffer), buffer.readBoolean(),
                    Wire.readString(buffer), Wire.readList(buffer, QuestView.CODEC),
                    Face.CODEC.decode(buffer), Gear.CODEC.decode(buffer)));

    public VillagerCard {
        java.util.Objects.requireNonNull(name, "name");
        java.util.Objects.requireNonNull(village, "village");
        java.util.Objects.requireNonNull(profession, "profession");
        java.util.Objects.requireNonNull(trade, "trade");
        java.util.Objects.requireNonNull(spouse, "spouse");
        java.util.Objects.requireNonNull(activity, "activity");
        java.util.Objects.requireNonNull(anchor, "anchor");
        java.util.Objects.requireNonNull(band, "band");
        java.util.Objects.requireNonNull(temper, "temper");
        parents = List.copyOf(parents);
        quests = List.copyOf(quests);
        java.util.Objects.requireNonNull(face, "face");
        java.util.Objects.requireNonNull(gear, "gear");
    }

    /** A card whose gear is not told. */
    public VillagerCard(int entity, String name, String village, String profession, int level, boolean baby,
                        boolean serving, String trade, String spouse, List<String> parents, int children,
                        String activity, boolean home, boolean requests, MarketOffer.Anchor anchor, boolean known,
                        int relation, String band, boolean trades, String temper, List<QuestView> quests, Face face) {
        this(entity, name, village, profession, level, baby, serving, trade, spouse, parents, children, activity, home, requests,
                anchor, known, relation, band, trades, temper, quests, face, Gear.NONE);
    }

    /** The same card, its person wearing and riding {@code worn}. */
    public VillagerCard withGear(Gear worn) {
        return new VillagerCard(entity, name, village, profession, level, baby, serving, trade, spouse, parents, children, activity,
                home, requests, anchor, known, relation, band, trades, temper, quests, face, worn);
    }

    @Override
    public Type<VillagerCard> type() {
        return TYPE;
    }
}
