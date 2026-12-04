package com.devscafe.citymustgrow.common.connection;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.Handshake;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import org.junit.jupiter.api.Test;

class HandshakeTaskTest {

    @Test
    void sends_exactly_this_builds_handshake() {
        List<Packet<?>> sent = new ArrayList<>();

        new HandshakeTask().start(sent::add);

        assertThat(sent).singleElement()
                .isInstanceOfSatisfying(ClientboundCustomPayloadPacket.class,
                        packet -> assertThat(packet.payload()).isEqualTo(Handshake.current()));
    }

    @Test
    void ends_on_the_next_tick_without_waiting_for_an_answer() {
        assertThat(new HandshakeTask().tick()).isTrue();
    }

    @Test
    void is_identified_by_the_versioned_channel() {
        assertThat(HandshakeTask.TYPE.id()).isEqualTo(Handshake.TYPE.id().toString());
    }
}
