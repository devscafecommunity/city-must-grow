package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.api.ResourceId;

/**
 * Prices of one good for one trader right now: what a lot would fetch and cost (before the
 * treasury, reserve and the trader's purse limit it), plus the context to show next to them.
 * {@code buyCost} is 0 when there is nothing above the reserve to sell.
 */
public record Quote(ResourceId item, long lot, long stock, double unitPrice, long sellValue, long buyCost,
                    long treasury, int bonusBasisPoints) {
}
