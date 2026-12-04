package com.devscafe.citymustgrow.core.network;

/** Port: where a dimension's {@link VillageNetwork} lives between ticks and across restarts. */
public interface NetworkStore {

    VillageNetwork network();

    /** Call after changing the network so the adapter persists it. */
    void changed();
}
