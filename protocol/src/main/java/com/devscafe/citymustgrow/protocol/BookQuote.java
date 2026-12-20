package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: a book closed (decision livros §6): its words and quote, the skill it taught
 * and how much, the perk it unlocked ({@code ""} if none), and whether it was read before (a book
 * known already only shows its quote again).
 */
public record BookQuote(String title, String author, String quote, String skill, int xp, String perk, boolean again)
        implements CustomPacketPayload {

    public static final Type<BookQuote> TYPE = new Type<>(ProtocolVersion.channel("book_quote"));

    public static final StreamCodec<FriendlyByteBuf, BookQuote> CODEC = StreamCodec.of(
            (buffer, quote) -> {
                buffer.writeUtf(quote.title(), Wire.MAX_STRING);
                buffer.writeUtf(quote.author(), Wire.MAX_STRING);
                buffer.writeUtf(quote.quote(), Wire.MAX_STRING);
                buffer.writeUtf(quote.skill(), Wire.MAX_STRING);
                buffer.writeVarInt(quote.xp());
                buffer.writeUtf(quote.perk(), Wire.MAX_STRING);
                buffer.writeBoolean(quote.again());
            },
            buffer -> new BookQuote(Wire.readString(buffer), Wire.readString(buffer), Wire.readString(buffer), Wire.readString(buffer),
                    buffer.readVarInt(), Wire.readString(buffer), buffer.readBoolean()));

    public BookQuote {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(author, "author");
        Objects.requireNonNull(quote, "quote");
        Objects.requireNonNull(skill, "skill");
        Objects.requireNonNull(perk, "perk");
    }

    /** Whether the book unlocked a perk. */
    public boolean unlocked() {
        return !perk.isEmpty();
    }

    @Override
    public Type<BookQuote> type() {
        return TYPE;
    }
}
