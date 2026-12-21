package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class ReadingPayloadsTest {

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    static ReadingView reading() {
        return new ReadingView(true,
                Optional.of(new ReadingView.Current("citymustgrow.skillbook.mircilium_the_great.title",
                        "citymustgrow.skillbook.mircilium_the_great.author", "leadership", 12_000, 36_000, ReadingView.Where.AWAY)),
                List.of(new ReadingView.Read("A Ledger", "Plain Author", "Plain words.", "trade")), List.of("eye_for_business"));
    }

    @Test
    void the_reading_survives_the_wire_with_and_without_a_book_under_way() {
        for (var view : List.of(reading(), ReadingView.NONE)) {
            var buffer = buffer();
            ReadingView.CODEC.encode(buffer, view);
            assertThat(ReadingView.CODEC.decode(buffer)).isEqualTo(view);
            assertThat(buffer.readableBytes()).isZero();
        }
    }

    @Test
    void a_closed_book_survives_the_wire() {
        var quote = new BookQuote("t", "a", "q", "trade", 300, "eye_for_business", false);
        var buffer = buffer();
        BookQuote.CODEC.encode(buffer, quote);
        assertThat(BookQuote.CODEC.decode(buffer)).isEqualTo(quote);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(quote.unlocked()).isTrue();
        assertThat(new BookQuote("t", "a", "q", "trade", 0, "", true).unlocked()).isFalse();
    }

    @Test
    void the_share_read_is_kept_within_the_book() {
        var current = reading().current().orElseThrow();
        assertThat(current.fraction()).isEqualTo(1.0 / 3);
        assertThat(new ReadingView.Current("t", "a", "s", 50, 0, ReadingView.Where.READY).fraction()).isEqualTo(1.0);
        assertThat(new ReadingView.Current("t", "a", "s", 90, 60, ReadingView.Where.READY).fraction()).isEqualTo(1.0);
    }

    @Test
    void a_bad_place_of_the_book_is_refused() {
        var buffer = buffer();
        buffer.writeBoolean(true);
        buffer.writeBoolean(true);
        buffer.writeUtf("t");
        buffer.writeUtf("a");
        buffer.writeUtf("s");
        buffer.writeVarInt(1);
        buffer.writeVarInt(2);
        buffer.writeVarInt(ReadingView.Where.values().length);
        assertThatThrownBy(() -> ReadingView.CODEC.decode(buffer)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_readings_channels_carry_the_protocol_version() {
        assertThat(List.of(ReadingView.TYPE.id(), BookQuote.TYPE.id())).allMatch(id -> id.getPath().endsWith("/v" + ProtocolVersion.CURRENT));
    }
}
