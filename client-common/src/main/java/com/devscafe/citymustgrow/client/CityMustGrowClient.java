package com.devscafe.citymustgrow.client;

import com.devscafe.citymustgrow.protocol.Handshake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client composition root shared by both loaders, the counterpart of {@code CityMustGrow} on the
 * server. A loader's client entrypoint creates one instance and forwards network events here.
 */
public final class CityMustGrowClient {

    private static final Logger LOG = LoggerFactory.getLogger("citymustgrow/client");

    private final ClientSession session = new ClientSession();

    public void onHandshake(Handshake handshake) {
        session.onHandshake(handshake);
        LOG.info("Connected to a City Must Grow server (protocol v{})", handshake.protocolVersion());
    }

    public void onDisconnect() {
        session.onDisconnect();
    }

    public ClientSession session() {
        return session;
    }
}
