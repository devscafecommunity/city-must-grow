package com.devscafe.citymustgrow.core.trade;

class InMemoryTradeLedgerTest extends TradeLedgerContract {

    @Override
    protected TradeLedger newLedger() {
        return new InMemoryTradeLedger();
    }
}
