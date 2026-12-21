package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the player's reading, for the sheet's reading tab (decision livros §7): the
 * book under way and where it is, the books read with their quotes, and the perks books unlocked.
 * Words travel as lang keys (or a data pack's plain text); the client words them.
 *
 * @param enabled whether books teach at all now
 */
public record ReadingView(boolean enabled, Optional<Current> current, List<Read> read, List<String> perks)
        implements CustomPacketPayload {

    /** Where the book under way is. */
    public enum Where {
        /** On the reader: reading goes on with the game's days. */
        WITH_YOU,
        /** Not on the reader (stored, dropped, stolen): reading waits, the bookmark stays in the book. */
        AWAY,
        /** Every page read: it waits to be closed (used). */
        READY
    }

    /** The book under way: its words, the skill it teaches, how far (ticks) of how far it goes, and where it is. */
    public record Current(String title, String author, String skill, int read, int total, Where where) {

        static final StreamCodec<FriendlyByteBuf, Current> CODEC = StreamCodec.of(
                (buffer, current) -> {
                    buffer.writeUtf(current.title(), Wire.MAX_STRING);
                    buffer.writeUtf(current.author(), Wire.MAX_STRING);
                    buffer.writeUtf(current.skill(), Wire.MAX_STRING);
                    buffer.writeVarInt(current.read());
                    buffer.writeVarInt(current.total());
                    buffer.writeVarInt(current.where().ordinal());
                },
                buffer -> new Current(Wire.readString(buffer), Wire.readString(buffer), Wire.readString(buffer), buffer.readVarInt(),
                        buffer.readVarInt(), PlayerSheetView.readEnum(buffer, Where.values())));

        public Current {
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(author, "author");
            Objects.requireNonNull(skill, "skill");
            Objects.requireNonNull(where, "where");
        }

        /** The share read, for a gauge. */
        public double fraction() {
            return total <= 0 ? 1.0 : Math.clamp((double) read / total, 0.0, 1.0);
        }
    }

    /** A book read: its words and the skill it taught. */
    public record Read(String title, String author, String quote, String skill) {

        static final StreamCodec<FriendlyByteBuf, Read> CODEC = StreamCodec.of(
                (buffer, read) -> {
                    buffer.writeUtf(read.title(), Wire.MAX_STRING);
                    buffer.writeUtf(read.author(), Wire.MAX_STRING);
                    buffer.writeUtf(read.quote(), Wire.MAX_STRING);
                    buffer.writeUtf(read.skill(), Wire.MAX_STRING);
                },
                buffer -> new Read(Wire.readString(buffer), Wire.readString(buffer), Wire.readString(buffer), Wire.readString(buffer)));

        public Read {
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(author, "author");
            Objects.requireNonNull(quote, "quote");
            Objects.requireNonNull(skill, "skill");
        }
    }

    public static final ReadingView NONE = new ReadingView(true, Optional.empty(), List.of(), List.of());

    public static final Type<ReadingView> TYPE = new Type<>(ProtocolVersion.channel("reading"));

    public static final StreamCodec<FriendlyByteBuf, ReadingView> CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeBoolean(view.enabled());
                buffer.writeBoolean(view.current().isPresent());
                view.current().ifPresent(current -> Current.CODEC.encode(buffer, current));
                Wire.writeList(buffer, view.read(), Read.CODEC);
                Wire.writeList(buffer, view.perks(), Wire.STRING);
            },
            buffer -> new ReadingView(buffer.readBoolean(),
                    buffer.readBoolean() ? Optional.of(Current.CODEC.decode(buffer)) : Optional.empty(),
                    Wire.readList(buffer, Read.CODEC), Wire.readList(buffer, Wire.STRING)));

    public ReadingView {
        Objects.requireNonNull(current, "current");
        read = List.copyOf(read);
        perks = List.copyOf(perks);
    }

    @Override
    public Type<ReadingView> type() {
        return TYPE;
    }
}
