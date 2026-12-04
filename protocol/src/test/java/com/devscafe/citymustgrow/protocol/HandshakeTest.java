package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class HandshakeTest {

    @Test
    void a_handshake_survives_the_wire() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());

        Handshake.CODEC.encode(buffer, new Handshake(7));

        assertThat(Handshake.CODEC.decode(buffer)).isEqualTo(new Handshake(7));
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void the_server_sends_the_version_of_this_build() {
        assertThat(Handshake.current().protocolVersion()).isEqualTo(ProtocolVersion.CURRENT);
    }

    @Test
    void the_channel_carries_the_protocol_version() {
        assertThat(Handshake.TYPE.id().toString())
                .isEqualTo("citymustgrow:handshake/v" + ProtocolVersion.CURRENT);
    }

    @Test
    void builds_on_different_versions_never_share_a_channel() {
        assertThat(ProtocolVersion.channel("handshake", 1))
                .isNotEqualTo(ProtocolVersion.channel("handshake", 2));
    }
}
