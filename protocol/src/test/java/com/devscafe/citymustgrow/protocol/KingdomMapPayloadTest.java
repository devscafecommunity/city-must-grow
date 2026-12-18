package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class KingdomMapPayloadTest {

    @Test
    void a_kingdoms_map_survives_the_wire() {
        var road = new KingdomMap.Line(List.of(new KingdomMap.Point(0, 0), new KingdomMap.Point(120, -40)));
        var map = new KingdomMap(
                List.of(new KingdomMap.Place("Pedra Alta", 10, 20, 4, 48, 0, true),
                        new KingdomMap.Place("Vale Fundo", 130, -40, 2, 30, -1, false)),
                List.of(new KingdomMap.Realm("Pedra Alta", 0xAA3322)),
                List.of(road),
                List.of(new KingdomMap.TradeRoute(road, "Pedra Alta", "Vale Fundo", 0.25F)),
                List.of(new KingdomMap.Mark("Steve", 5, 6)),
                Optional.of(new KingdomMap.Mark("", 7, 8)), "Pedra Alta");
        var buffer = new FriendlyByteBuf(Unpooled.buffer());

        KingdomMap.CODEC.encode(buffer, map);

        assertThat(KingdomMap.CODEC.decode(buffer)).isEqualTo(map);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(KingdomMap.TYPE.id().getPath()).endsWith("/v" + ProtocolVersion.CURRENT);
    }

    @Test
    void a_bad_packet_cannot_ask_for_a_huge_land() {
        var map = new KingdomMap(List.of(new KingdomMap.Place("X", 0, 0, 1, 100_000, -1, false)), List.of(), List.of(),
                List.of(), List.of(), Optional.empty(), "");
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        KingdomMap.CODEC.encode(buffer, map);
        assertThat(KingdomMap.CODEC.decode(buffer).places().getFirst().radius()).isEqualTo(KingdomMap.MAX_RADIUS);
    }
}
