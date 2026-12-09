package com.devscafe.citymustgrow.protocol;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import net.minecraft.resources.Identifier;

/**
 * The protocol version this build speaks. Bumped by hand whenever a payload's wire shape changes.
 *
 * <p>The version is part of every channel id ({@link #channel}), so a client and a server on
 * different versions simply do not share channels: the server sees the client cannot receive
 * {@link Handshake} and refuses it during configuration, before any game payload is exchanged.
 */
public final class ProtocolVersion {

    public static final int CURRENT = 15;

    private ProtocolVersion() {
    }

    /** {@code citymustgrow:<name>/v<CURRENT>}: the id of a channel at this protocol version. */
    public static Identifier channel(String name) {
        return channel(name, CURRENT);
    }

    static Identifier channel(String name, int version) {
        return Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, name + "/v" + version);
    }
}
