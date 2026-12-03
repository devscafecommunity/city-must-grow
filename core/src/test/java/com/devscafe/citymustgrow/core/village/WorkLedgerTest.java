package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import org.junit.jupiter.api.Test;

class WorkLedgerTest {

    private static final ResourceId JOB = ResourceId.parse("citymustgrow:woodcutter");

    @Test
    void accumulates_and_settles() {
        var ledger = new WorkLedger();
        ledger.recordDelivery(JOB, 3);
        ledger.recordDelivery(JOB, 4);

        assertThat(ledger.delivered(JOB)).isEqualTo(7);
        assertThat(ledger.settle(JOB)).isEqualTo(7);
        assertThat(ledger.delivered(JOB)).isZero();
        assertThat(ledger.entries()).isEmpty();
    }

    @Test
    void rejects_negative_deliveries() {
        assertThatThrownBy(() -> new WorkLedger().recordDelivery(JOB, -1)).isInstanceOf(IllegalArgumentException.class);
    }
}
