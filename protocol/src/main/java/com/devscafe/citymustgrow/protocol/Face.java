package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * Whose face a screen draws next to a name (the card, the census, the garrison): enough for the
 * client to pick the very skin the person wears in the world ({@code PeopleSkins}): their outfit,
 * who they are (the body's id, which picks the look) and whether a man or a woman.
 *
 * @param outfit one of {@link ActorView#OUTFITS} or a troop's; empty for no face (a golem)
 */
public record Face(String outfit, UUID who, ActorView.Sex sex) {

    /** No face to draw. */
    public static final Face NONE = new Face("", new UUID(0, 0), ActorView.Sex.UNKNOWN);

    public static final StreamCodec<FriendlyByteBuf, Face> CODEC = StreamCodec.of(
            (buffer, face) -> {
                buffer.writeUtf(face.outfit(), Wire.MAX_STRING);
                UUIDUtil.STREAM_CODEC.encode(buffer, face.who());
                buffer.writeByte(face.sex().ordinal());
            },
            buffer -> new Face(Wire.readString(buffer), UUIDUtil.STREAM_CODEC.decode(buffer), ActorView.Sex.of(buffer.readByte())));

    public Face {
        Objects.requireNonNull(outfit, "outfit");
        Objects.requireNonNull(who, "who");
        Objects.requireNonNull(sex, "sex");
    }

    /** Whether there is a face to draw. */
    public boolean shown() {
        return !outfit.isEmpty();
    }
}
