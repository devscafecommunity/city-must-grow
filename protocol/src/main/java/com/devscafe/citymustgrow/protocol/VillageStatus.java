package com.devscafe.citymustgrow.protocol;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, about once a second while the player is in a village (and once more when they
 * leave it, with {@code inside} false): what the HUD shows, which is little on purpose: where the
 * player is and whether it is under attack. Everything else is read at the village's lectern
 * ({@link VillageBook}). Read-only: the player is no mayor.
 *
 * @param level the village's level, 1 (a hamlet) upwards; the client names it
 */
public record VillageStatus(boolean inside, String name, int level, boolean alarm, int threats)
        implements CustomPacketPayload {

    public static final Type<VillageStatus> TYPE = new Type<>(ProtocolVersion.channel("village_status"));

    /** The player is in no village. */
    public static final VillageStatus OUTSIDE = new VillageStatus(false, "", 1, false, 0);

    public static final StreamCodec<FriendlyByteBuf, VillageStatus> CODEC = StreamCodec.of(
            (buffer, status) -> {
                buffer.writeBoolean(status.inside());
                buffer.writeUtf(status.name(), Wire.MAX_STRING);
                buffer.writeVarInt(status.level());
                buffer.writeBoolean(status.alarm());
                buffer.writeVarInt(status.threats());
            },
            buffer -> new VillageStatus(buffer.readBoolean(), Wire.readString(buffer), buffer.readVarInt(),
                    buffer.readBoolean(), buffer.readVarInt()));

    @Override
    public Type<VillageStatus> type() {
        return TYPE;
    }
}
