package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.trade.Standing;
import com.devscafe.citymustgrow.core.trade.TradeLedger;
import com.devscafe.citymustgrow.core.trade.TradeRecord;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.io.UncheckedIOException;
import java.util.List;

/** A {@link TradeLedger} that also writes each trade to the {@link TradeAuditLog}; a failing file never fails a trade. */
final class AuditedLedger implements TradeLedger {

    private final TradeLedger delegate;
    private final TradeAuditLog audit;

    AuditedLedger(TradeLedger delegate, TradeAuditLog audit) {
        this.delegate = delegate;
        this.audit = audit;
    }

    @Override
    public Standing standing(VillageId village, TraderId trader) {
        return delegate.standing(village, trader);
    }

    @Override
    public void record(VillageId village, TradeRecord trade, Standing standing) {
        delegate.record(village, trade, standing);
        try {
            audit.append(village, trade);
        } catch (UncheckedIOException e) {
            CityMustGrow.LOG.warn("could not write the trade audit log", e);
        }
    }

    @Override
    public List<TradeRecord> history(VillageId village) {
        return delegate.history(village);
    }
}
