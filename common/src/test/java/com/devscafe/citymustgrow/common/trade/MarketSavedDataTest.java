package com.devscafe.citymustgrow.common.trade;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.trade.Standing;
import com.devscafe.citymustgrow.core.trade.TradeLedger;
import com.devscafe.citymustgrow.core.trade.TradeLedgerContract;
import com.devscafe.citymustgrow.core.trade.TradeRecord;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class MarketSavedDataTest extends TradeLedgerContract {

    @Override
    protected TradeLedger newLedger() {
        return new MarketSavedData();
    }

    @Test
    void survives_an_nbt_round_trip() {
        var data = new MarketSavedData();
        data.record(VILLAGE, sale(ALEX, 10), new Standing(40, 13, 2));
        data.record(VILLAGE, new TradeRecord(20, STEVE, TradeRecord.Side.BOUGHT, IRON, 5, 3), new Standing(0, 3, 0));
        data.record(OTHER_VILLAGE, sale(ALEX, 30), new Standing(-7, 0, 1));

        var reloaded = roundTrip(data);

        assertThat(reloaded.standing(VILLAGE, ALEX)).isEqualTo(new Standing(40, 13, 2));
        assertThat(reloaded.standing(VILLAGE, STEVE)).isEqualTo(new Standing(0, 3, 0));
        assertThat(reloaded.standing(OTHER_VILLAGE, ALEX)).isEqualTo(new Standing(-7, 0, 1));
        assertThat(reloaded.history(VILLAGE)).isEqualTo(data.history(VILLAGE));
        assertThat(reloaded.history(OTHER_VILLAGE)).isEqualTo(data.history(OTHER_VILLAGE));
    }

    @Test
    void recording_marks_the_data_dirty() {
        var data = new MarketSavedData();

        data.record(VILLAGE, sale(ALEX, 1), Standing.NEW);

        assertThat(data.isDirty()).isTrue();
    }

    @Test
    void stores_the_schema_format_version() {
        Tag tag = MarketSavedData.CODEC.encodeStart(NbtOps.INSTANCE, new MarketSavedData()).getOrThrow();

        assertThat(((CompoundTag) tag).getIntOr("format", -1)).isEqualTo(MarketSavedData.FORMAT);
    }

    private static MarketSavedData roundTrip(MarketSavedData data) {
        Tag tag = MarketSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return MarketSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }
}
