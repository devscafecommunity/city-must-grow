package com.devscafe.citymustgrow.core.cartography;

/** What a building is for, as the governor's zones see it. */
public enum Use {
    RESIDENTIAL,
    FARMLAND,
    WORKSHOP,
    /** For the whole village (its hall, its church, its towers): bound by no zone but land kept clear. */
    CIVIC
}
