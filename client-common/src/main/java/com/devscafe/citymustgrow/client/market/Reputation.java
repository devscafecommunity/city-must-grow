package com.devscafe.citymustgrow.client.market;

/** How the market screen writes the reputation a sale earns. */
final class Reputation {

    private Reputation() {
    }

    /** A multiplier given in percent, as people read it: 200 → "2", 250 → "2.5", 167 → "1.7". */
    static String times(int percent) {
        int tenths = Math.round(percent / 10f);
        return tenths % 10 == 0 ? Integer.toString(tenths / 10) : (tenths / 10) + "." + (tenths % 10);
    }
}
