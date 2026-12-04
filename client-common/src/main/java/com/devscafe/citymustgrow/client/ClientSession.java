package com.devscafe.citymustgrow.client;

import com.devscafe.citymustgrow.protocol.Handshake;
import java.util.OptionalInt;

/**
 * What this client knows about the server it is connected to. Screens and renderers ask it
 * before drawing anything of the mod: on a server without City Must Grow there is nothing to show.
 *
 * <p>Written from the network handlers, read from the render thread, hence {@code volatile}.
 */
public final class ClientSession {

    private volatile OptionalInt serverProtocol = OptionalInt.empty();

    public void onHandshake(Handshake handshake) {
        serverProtocol = OptionalInt.of(handshake.protocolVersion());
    }

    public void onDisconnect() {
        serverProtocol = OptionalInt.empty();
    }

    /** Whether the current server announced City Must Grow during configuration. */
    public boolean connectedToCityMustGrow() {
        return serverProtocol.isPresent();
    }

    public OptionalInt serverProtocol() {
        return serverProtocol;
    }
}
