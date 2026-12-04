package com.devscafe.citymustgrow.protocol;

/**
 * The protocol version this build speaks. Bumped whenever a message's wire shape changes;
 * client and server compare it on join and refuse to talk past a mismatch instead of
 * misreading each other's bytes.
 */
public final class ProtocolVersion {

    public static final int CURRENT = 1;

    private ProtocolVersion() {
    }
}
