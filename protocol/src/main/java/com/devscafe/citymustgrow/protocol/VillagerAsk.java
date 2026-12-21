package com.devscafe.citymustgrow.protocol;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: from a villager's card ({@link VillagerCard}), the player asks the villager for
 * something, talks with them about something, or gives them something. The server checks the
 * villager is the one on the card and still within reach.
 *
 * @param entity the villager's entity id, as the card has it
 * @param what   what is asked
 */
public record VillagerAsk(int entity, What what) implements CustomPacketPayload {

    /** What a player may ask a villager. */
    public enum What {
        /** Its requests: what it makes to order ({@link RequestState}). */
        REQUESTS,
        /** The village's news ({@link VillagerSays} answers the talk). */
        NEWS,
        /** Rumours of other villages and of dangers. */
        RUMOURS,
        /** What they do. */
        WORK,
        /** Their family. */
        FAMILY,
        /** How the village is doing. */
        VILLAGE,
        /** A favour they ask of the player. */
        FAVOUR,
        /** The player gives them one of what they hold in their main hand. */
        GIFT,
        /** Someone else of the village: a friend, a rival, family. */
        PEOPLE,
        /** A gesture ({@code core.social.Gesture}): a compliment. */
        COMPLIMENT,
        /** A joke. */
        JOKE,
        /** A tease: for friends. */
        TEASE,
        /** A word of comfort: for a bad hour. */
        COMFORT,
        /** Court them: begin it, or a scene of it. */
        COURT,
        /** Ask them to marry. */
        PROPOSE,
        /** Persuade them to tell what they would not today. */
        PERSUADE,
        /** Intimidate them into it. */
        INTIMIDATE,
        /** Run off with the one courted, against their family's will. */
        ELOPE,
        /** Their trades, in the kit's trade screen ({@link TradeMenu}). */
        TRADE
    }

    public static final Type<VillagerAsk> TYPE = new Type<>(ProtocolVersion.channel("villager_ask"));

    public static final StreamCodec<FriendlyByteBuf, VillagerAsk> CODEC = StreamCodec.of(
            (buffer, ask) -> {
                buffer.writeVarInt(ask.entity());
                buffer.writeVarInt(ask.what().ordinal());
            },
            buffer -> {
                int entity = buffer.readVarInt();
                int what = buffer.readVarInt();
                if (what < 0 || what >= What.values().length) {
                    throw new IllegalArgumentException("no such ask: " + what);
                }
                return new VillagerAsk(entity, What.values()[what]);
            });

    public VillagerAsk {
        java.util.Objects.requireNonNull(what, "what");
    }

    @Override
    public Type<VillagerAsk> type() {
        return TYPE;
    }
}
