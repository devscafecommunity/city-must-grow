package com.devscafe.citymustgrow.core.progression;

/**
 * Turns a work-speed bonus into whole extra steps (decision ficha-do-jogador §4): each step adds
 * its percentage, and every hundred carried is one step more. Never takes a step away.
 */
public final class Pace {

    private static final int WHOLE = 100;
    private int carried;

    /** The extra steps a step at {@code percent} bonus earns now. */
    public int extra(int percent) {
        carried += Math.max(0, percent);
        int whole = carried / WHOLE;
        carried %= WHOLE;
        return whole;
    }
}
