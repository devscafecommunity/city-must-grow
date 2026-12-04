package com.devscafe.citymustgrow.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.Handshake;
import org.junit.jupiter.api.Test;

class ClientSessionTest {

    private final ClientSession session = new ClientSession();

    @Test
    void knows_nothing_before_the_server_says_hello() {
        assertThat(session.connectedToCityMustGrow()).isFalse();
        assertThat(session.serverProtocol()).isEmpty();
    }

    @Test
    void remembers_the_protocol_the_server_announced() {
        session.onHandshake(new Handshake(3));

        assertThat(session.connectedToCityMustGrow()).isTrue();
        assertThat(session.serverProtocol()).hasValue(3);
    }

    @Test
    void forgets_the_server_on_disconnect_so_the_next_one_starts_clean() {
        session.onHandshake(Handshake.current());

        session.onDisconnect();

        assertThat(session.connectedToCityMustGrow()).isFalse();
    }
}
