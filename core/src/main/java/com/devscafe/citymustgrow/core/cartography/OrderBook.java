package com.devscafe.citymustgrow.core.cartography;

import com.devscafe.citymustgrow.core.village.VillageId;

/** Port: where each village's orders are kept (a world keeps them on disk). */
public interface OrderBook {

    /** The village's orders; {@link Orders#NONE} if nobody gave any. */
    Orders of(VillageId village);

    /** The village's orders are these now. */
    void put(VillageId village, Orders orders);

    /** Nobody orders anything, and nothing is kept. */
    OrderBook NONE = new OrderBook() {
        @Override
        public Orders of(VillageId village) {
            return Orders.NONE;
        }

        @Override
        public void put(VillageId village, Orders orders) {
        }
    };
}
