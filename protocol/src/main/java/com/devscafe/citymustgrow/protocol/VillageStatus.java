package com.devscafe.citymustgrow.protocol;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, about once a second while the player is in a village (and once more when they
 * leave it, with {@code inside} false): what the HUD shows. Read-only: the player is no mayor.
 *
 * @param level    the village's level, 1 (a hamlet) upwards; the client names it
 * @param building translation-free building id under construction ({@code citymustgrow:house}),
 *                 empty when nothing is being built
 * @param progress percent of that building done, 0..100
 */
public record VillageStatus(boolean inside, String name, int level, int population, int homes, int guards, boolean alarm,
                            int threats, String building, int progress) implements CustomPacketPayload {

    public static final Type<VillageStatus> TYPE = new Type<>(ProtocolVersion.channel("village_status"));

    /** The player is in no village. */
    public static final VillageStatus OUTSIDE = new VillageStatus(false, "", 1, 0, 0, 0, false, 0, "", 0);

    public static final StreamCodec<FriendlyByteBuf, VillageStatus> CODEC = StreamCodec.of(
            (buffer, status) -> {
                buffer.writeBoolean(status.inside());
                buffer.writeUtf(status.name(), Wire.MAX_STRING);
                buffer.writeVarInt(status.level());
                buffer.writeVarInt(status.population());
                buffer.writeVarInt(status.homes());
                buffer.writeVarInt(status.guards());
                buffer.writeBoolean(status.alarm());
                buffer.writeVarInt(status.threats());
                buffer.writeUtf(status.building(), Wire.MAX_STRING);
                buffer.writeVarInt(status.progress());
            },
            buffer -> new VillageStatus(buffer.readBoolean(), Wire.readString(buffer), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(), buffer.readVarInt(),
                    Wire.readString(buffer), buffer.readVarInt()));

    /** Whether something is being built. */
    public boolean constructing() {
        return !building.isEmpty();
    }

    @Override
    public Type<VillageStatus> type() {
        return TYPE;
    }
}
