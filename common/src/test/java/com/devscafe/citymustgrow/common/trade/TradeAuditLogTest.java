package com.devscafe.citymustgrow.common.trade;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.trade.TradeRecord;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TradeAuditLogTest {

    private static final VillageId VILLAGE = new VillageId(new UUID(1, 1));
    private static final TraderId ALICE = new TraderId(new UUID(0xA, 0));
    private static final TraderId BOB = new TraderId(new UUID(0xB, 0));

    @TempDir
    Path dir;

    private static TradeRecord trade(TraderId who, String item, long time) {
        return new TradeRecord(time, who, TradeRecord.Side.SOLD, ResourceId.parse(item), 8, 3);
    }

    @Test
    void readsNewestFirstAndFiltersByTraderAndItem() {
        var log = new TradeAuditLog(dir.resolve("trades.log"));
        log.append(VILLAGE, trade(ALICE, "wheat", 1));
        log.append(VILLAGE, trade(BOB, "wheat", 2));
        log.append(VILLAGE, trade(ALICE, "iron_ingot", 3));

        assertThat(log.read(TradeAuditLog.Filter.ANY, 10)).hasSize(3);
        assertThat(log.read(TradeAuditLog.Filter.ANY, 10).getFirst()).startsWith("3\t");
        var alice = new TradeAuditLog.Filter(Optional.of("00000000-0000-000a"), Optional.empty(), Optional.empty());
        assertThat(log.read(alice, 10)).hasSize(2);
        var wheat = new TradeAuditLog.Filter(Optional.empty(), Optional.of("wheat"), Optional.empty());
        assertThat(log.read(wheat, 10)).hasSize(2);
        assertThat(log.read(TradeAuditLog.Filter.ANY, 1)).hasSize(1);
    }

    @Test
    void rotatesBySizeAndDropsTheOldest() throws Exception {
        var file = dir.resolve("trades.log");
        var log = new TradeAuditLog(file, 200, 2);
        for (int i = 0; i < 40; i++) {
            log.append(VILLAGE, trade(ALICE, "wheat", i));
        }
        assertThat(file).exists();
        assertThat(dir.resolve("trades.log.1")).exists();
        assertThat(dir.resolve("trades.log.2")).exists();
        assertThat(dir.resolve("trades.log.3")).doesNotExist();
        assertThat(Files.size(file)).isLessThanOrEqualTo(200);
        assertThat(log.read(TradeAuditLog.Filter.ANY, 100).getFirst()).startsWith("39\t");
        assertThat(log.read(TradeAuditLog.Filter.ANY, 100).size()).isLessThan(40);
    }

    @Test
    void anEmptyOrMissingFileReadsAsNothing() {
        assertThat(new TradeAuditLog(dir.resolve("none.log")).read(TradeAuditLog.Filter.ANY, 5)).isEmpty();
    }
}
