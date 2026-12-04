package com.devscafe.citymustgrow.core.defense;

/**
 * The village's attack group against several threats. It first gathers (so guards do not arrive
 * one by one to be overwhelmed), then fights together until the threats are gone; spreading out
 * in the melee does not send it back to gathering.
 */
public final class Squad {

    public enum Phase { MUSTER, ENGAGED }

    private Phase phase = Phase.MUSTER;

    public Phase phase() {
        return phase;
    }

    void engage() {
        phase = Phase.ENGAGED;
    }

    void standDown() {
        phase = Phase.MUSTER;
    }
}
