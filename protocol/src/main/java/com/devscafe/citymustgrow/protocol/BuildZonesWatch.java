package com.devscafe.citymustgrow.protocol;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the player turns the build zones outline on or off. */
public record BuildZonesWatch(boolean on) implements CustomPacketPayload {

    public static final Type<BuildZonesWatch> TYPE = new Type<>(ProtocolVersion.channel("build_zones_watch"));
    public static final StreamCodec<ByteBuf, BuildZonesWatch> CODEC =
            ByteBufCodecs.BOOL.map(BuildZonesWatch::new, BuildZonesWatch::on);

    @Override
    public Type<BuildZonesWatch> type() {
        return TYPE;
    }
}
