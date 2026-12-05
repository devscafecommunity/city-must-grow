package com.devscafe.citymustgrow.core.contract;

/** What a trade contract does with the village's market. */
public enum ContractMode {
    /** Emeralds in, the template good out (a standing buy order). */
    BUY,
    /** The template good in, emeralds out (a standing sell order). */
    SELL;

    public ContractMode other() {
        return this == BUY ? SELL : BUY;
    }
}
