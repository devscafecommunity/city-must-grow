package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.api.ResourceId;

/**
 * Prices of one good for one trader right now: what a lot would fetch, and what buying it would
 * cost ({@code buyLot} is the lot cut down to what the village can spare above its reserve; 0 when
 * it has none), plus the context to show next to them. The treasury and the trader's purse may
 * still limit an actual deal.
 */
public record Quote(ResourceId item, long lot, long stock, double unitPrice, long sellValue, long buyLot, long buyCost,
                    long treasury, int bonusBasisPoints) {
}
