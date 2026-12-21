package com.devscafe.citymustgrow.client.cartography;

/** What a click on the Hand's map does. */
public enum HandTool {
    /** Picks the lot under the pointer. */
    SELECT,
    /** A drag marks a zone of the kind chosen. */
    ZONE,
    /** A click gives back the zone under it. */
    ERASE,
    /** A click pins the building chosen there. */
    SPOT,
    /** Two clicks draw a road from the first to the second. */
    ROAD
}
