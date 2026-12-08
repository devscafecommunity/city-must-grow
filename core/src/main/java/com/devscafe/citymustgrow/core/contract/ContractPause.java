package com.devscafe.citymustgrow.core.contract;

import com.devscafe.citymustgrow.core.trade.Deal;

/** Why a contract is not trading right now (R1.25), or {@link #NONE} when it is. */
public enum ContractPause {
    NONE,
    /** Nothing in the template slot: it does not know what to trade. */
    NO_TEMPLATE,
    /** No village market within reach. */
    NO_VILLAGE,
    /** A copy of a contract that stands elsewhere, or one over a limit: it does nothing. */
    REFUSED,
    /** The lease ran out and there are not enough emeralds in its slots for the rent. */
    LEASE,
    /** The village has no villager of the good's profession at the good's level. */
    NO_CRAFTSMAN,
    /** The contract has not reached the good's level yet. */
    LEVEL_TOO_LOW,
    /** It, its owner or its village made all the day's trades. */
    DAILY_LIMIT,
    /** Nothing in the inputs to pay with. */
    NO_PAYMENT,
    /** No room in the outputs. */
    OUTPUT_FULL,
    /** The village has none of the good to spare. */
    OUT_OF_STOCK,
    /** The village's treasury cannot pay for what it is sold. */
    VILLAGE_CANNOT_PAY,
    /** The village does not trade this good. */
    NOT_TRADED,
    /** The owner stole from the village or hurt its people: it will not deal with them for now. */
    UNTRUSTED,
    /** The market was busy (too many orders): it tries again at the next trade. */
    BUSY,
    /** The village's stock has no room for more of the good. */
    VILLAGE_FULL;

    /** The pause a refused deal means. */
    public static ContractPause of(Deal.Status status) {
        return switch (status) {
            case DONE -> NONE;
            case NOT_TRADED_HERE -> NOT_TRADED;
            case NOTHING_OFFERED, CANNOT_AFFORD -> NO_PAYMENT;
            case OUT_OF_STOCK -> OUT_OF_STOCK;
            case RATE_LIMITED -> BUSY;
            case WAREHOUSE_FULL -> VILLAGE_FULL;
            case VILLAGE_CANNOT_PAY -> VILLAGE_CANNOT_PAY;
            case UNTRUSTED -> UNTRUSTED;
            case INVENTORY_FULL -> OUTPUT_FULL;
        };
    }

    /** The pause a closed catalog gate means. */
    public static ContractPause of(ContractCatalog.Refusal refusal) {
        return refusal == ContractCatalog.Refusal.NO_CRAFTSMAN ? NO_CRAFTSMAN : LEVEL_TOO_LOW;
    }
}
