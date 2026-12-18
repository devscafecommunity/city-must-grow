package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: at a strategist's table ({@link GarrisonPanel}), the player chooses the branch a
 * soldier is upgraded into when it has the experience (decision arvores-de-tropas §4). The server
 * checks the soldier is of the village whose table the player stands by and that the branch is one of
 * its troop's, then sends the panel again.
 *
 * @param entity the soldier's entity id, as the panel has it
 * @param branch the troop chosen (a persona id, one of {@link GarrisonPanel.Guard#branches}); empty: the village chooses
 */
public record GarrisonBranch(int entity, String branch) implements CustomPacketPayload {

    public static final Type<GarrisonBranch> TYPE = new Type<>(ProtocolVersion.channel("garrison_branch"));

    public static final StreamCodec<FriendlyByteBuf, GarrisonBranch> CODEC = StreamCodec.of(
            (buffer, choice) -> {
                buffer.writeVarInt(choice.entity());
                buffer.writeUtf(choice.branch(), Wire.MAX_STRING);
            },
            buffer -> new GarrisonBranch(buffer.readVarInt(), Wire.readString(buffer)));

    public GarrisonBranch {
        Objects.requireNonNull(branch, "branch");
    }

    @Override
    public Type<GarrisonBranch> type() {
        return TYPE;
    }
}
