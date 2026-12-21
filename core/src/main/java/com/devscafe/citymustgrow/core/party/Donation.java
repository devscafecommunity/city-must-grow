package com.devscafe.citymustgrow.core.party;

/**
 * Donating a follower to a village's garrison (decision guarnicao-doacao-de-tropas): free, in
 * contrast to a village hiring a new guard of its own for emeralds. Only one with a body here may
 * be handed over: a stashed follower has already left the world, and a prisoner is no follower.
 */
public final class Donation {

    private Donation() {
    }

    /** Whether a member told {@code stance} may be donated to a village's garrison right now. */
    public static boolean eligible(Stance stance) {
        return stance.bodied();
    }
}
