package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.api.ResourceId;

/** What a trade request came to: how many units changed hands for how many emeralds, or why none did. */
public record Deal(Status status, ResourceId item, long quantity, long emeralds) {

    public enum Status {
        DONE,
        NOT_TRADED_HERE,
        NOTHING_OFFERED,
        /** The village's stock has no room for more of the good. */
        WAREHOUSE_FULL,
        VILLAGE_CANNOT_PAY,
        OUT_OF_STOCK,
        CANNOT_AFFORD,
        /** The trader stole from the village: it will not buy from them until trust is earned back. */
        UNTRUSTED,
        /** Too many orders too quickly: the click-rate limit. */
        RATE_LIMITED,
        /** The player's inventory has no room: nothing changed hands and nothing drops on the ground. */
        INVENTORY_FULL
    }

    public static Deal refused(Status status, ResourceId item) {
        return new Deal(status, item, 0, 0);
    }

    public boolean done() {
        return status == Status.DONE;
    }
}
