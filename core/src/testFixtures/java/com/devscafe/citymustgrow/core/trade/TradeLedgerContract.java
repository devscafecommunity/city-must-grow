package com.devscafe.citymustgrow.core.trade;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.UUID;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** Behaviour every {@link TradeLedger} implementation must have. */
public abstract class TradeLedgerContract {

    protected static final VillageId VILLAGE = new VillageId(new UUID(0, 1));
    protected static final VillageId OTHER_VILLAGE = new VillageId(new UUID(0, 2));
    protected static final TraderId ALEX = new TraderId(new UUID(1, 1));
    protected static final TraderId STEVE = new TraderId(new UUID(1, 2));
    protected static final ResourceId IRON = ResourceId.parse("iron_ingot");

    protected abstract TradeLedger newLedger();

    protected static TradeRecord sale(TraderId trader, long time) {
        return new TradeRecord(time, trader, TradeRecord.Side.SOLD, IRON, 64, 13);
    }

    @Test
    void strangers_start_with_a_neutral_standing() {
        assertThat(newLedger().standing(VILLAGE, ALEX)).isEqualTo(Standing.NEW);
    }

    @Test
    void standing_is_kept_per_trader_and_per_village() {
        var ledger = newLedger();

        ledger.record(VILLAGE, sale(ALEX, 1), new Standing(5, 13, 0));

        assertThat(ledger.standing(VILLAGE, ALEX)).isEqualTo(new Standing(5, 13, 0));
        assertThat(ledger.standing(VILLAGE, STEVE)).isEqualTo(Standing.NEW);
        assertThat(ledger.standing(OTHER_VILLAGE, ALEX)).isEqualTo(Standing.NEW);
    }

    @Test
    void history_keeps_the_latest_trades_in_order() {
        var ledger = newLedger();

        LongStream.range(0, TradeLedger.HISTORY_SIZE + 3).forEach(time -> ledger.record(VILLAGE, sale(ALEX, time), Standing.NEW));

        assertThat(ledger.history(VILLAGE)).hasSize(TradeLedger.HISTORY_SIZE);
        assertThat(ledger.history(VILLAGE).getFirst().gameTime()).isEqualTo(3);
        assertThat(ledger.history(VILLAGE).getLast().gameTime()).isEqualTo(TradeLedger.HISTORY_SIZE + 2);
        assertThat(ledger.history(OTHER_VILLAGE)).isEmpty();
    }
}
