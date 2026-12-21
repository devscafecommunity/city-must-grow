package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: a talk with someone in a tavern (decision tavernas-e-mercenarios, «taberna
 * viva»): the man a mercenary band sent (plain: who they are, their terms, hire), a companion sitting
 * at a table (who they are, their story, what they think of the others, their terms, ask them to
 * join) or a traveller (a bard's news and songs, a bookseller's or a merchant's wares). The tavern as
 * this player sees it rides along ({@link TavernView}: the band's or the companion's terms and
 * whether they may be had now); a traveller's words are the server's ({@code said}). Keys only; the
 * client words them.
 *
 * @param subject who is talked to
 * @param id      the band's index, the companion's id or the visitor's id, as text
 * @param name    their name, as the world shows it (a visitor's; a band's and a companion's come from the tavern)
 * @param face    their face
 * @param gear    what they wear and hold
 * @param said    what a visitor says first, as translation keys and their arguments
 * @param anchor  where they are: the talk ends when the player walks away
 * @param tavern  the tavern as this player sees it
 */
public record TavernTalk(Subject subject, String id, String name, Face face, Gear gear, List<Line> said,
                         MarketOffer.Anchor anchor, TavernView tavern) implements CustomPacketPayload {

    /** Who is talked to. */
    public enum Subject { BAND, COMPANION, BARD, BOOKSELLER, MERCHANT }

    /** A line said: a translation key and its arguments (already words, as text). */
    public record Line(String key, List<String> args) {

        static final StreamCodec<FriendlyByteBuf, Line> CODEC = StreamCodec.of(
                (buffer, line) -> {
                    buffer.writeUtf(line.key(), Wire.MAX_STRING);
                    Wire.writeList(buffer, line.args(), Wire.STRING);
                },
                buffer -> new Line(Wire.readString(buffer), Wire.readList(buffer, Wire.STRING)));

        public Line {
            Objects.requireNonNull(key, "key");
            args = List.copyOf(args);
        }
    }

    public static final Type<TavernTalk> TYPE = new Type<>(ProtocolVersion.channel("tavern_talk"));

    public static final StreamCodec<FriendlyByteBuf, TavernTalk> CODEC = StreamCodec.of(
            (buffer, talk) -> {
                buffer.writeVarInt(talk.subject().ordinal());
                buffer.writeUtf(talk.id(), Wire.MAX_STRING);
                buffer.writeUtf(talk.name(), Wire.MAX_STRING);
                Face.CODEC.encode(buffer, talk.face());
                Gear.CODEC.encode(buffer, talk.gear());
                Wire.writeList(buffer, talk.said(), Line.CODEC);
                MarketOffer.Anchor.CODEC.encode(buffer, talk.anchor());
                TavernView.CODEC.encode(buffer, talk.tavern());
            },
            buffer -> new TavernTalk(PlayerSheetView.readEnum(buffer, Subject.values()), Wire.readString(buffer),
                    Wire.readString(buffer), Face.CODEC.decode(buffer), Gear.CODEC.decode(buffer), Wire.readList(buffer, Line.CODEC),
                    MarketOffer.Anchor.CODEC.decode(buffer), TavernView.CODEC.decode(buffer)));

    public TavernTalk {
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(face, "face");
        Objects.requireNonNull(gear, "gear");
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(tavern, "tavern");
        said = List.copyOf(said);
    }

    /** The band talked to, if it is one and the tavern still shows it. */
    public java.util.Optional<TavernView.Band> band() {
        return subject != Subject.BAND ? java.util.Optional.empty()
                : tavern.bands().stream().filter(band -> Integer.toString(band.index()).equals(id)).findFirst();
    }

    /** The companion talked to, if it is one and the tavern still shows them. */
    public java.util.Optional<TavernView.Hero> hero() {
        return subject != Subject.COMPANION ? java.util.Optional.empty()
                : tavern.companions().stream().filter(hero -> hero.id().equals(id)).findFirst();
    }

    @Override
    public Type<TavernTalk> type() {
        return TYPE;
    }
}
