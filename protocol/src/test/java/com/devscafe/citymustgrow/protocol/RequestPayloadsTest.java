package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class RequestPayloadsTest {

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void the_requests_state_survives_the_wire() {
        var state = new RequestState(true, "minecraft:toolsmith", 5, new MarketOffer.Anchor(1.5, 64, -3.5, 8), 37,
                List.of(new RequestState.Option("minecraft:iron_pickaxe", 1, false,
                                List.of(new RequestState.Material("minecraft:iron_ingot", 3, 10),
                                        new RequestState.Material("minecraft:stick", 2, 0)),
                                List.of(new RequestState.Grade(5, 9, 6), new RequestState.Grade(6, 11, 7))),
                        new RequestState.Option("minecraft:diamond_pickaxe", 4, true, List.of(), List.of())),
                List.of(new RequestState.Rare("minecraft:mending", 5, false, 1, 24)),
                List.of(new RequestState.Delivery(7, "minecraft:iron_pickaxe", 12, "minecraft:mending", 0),
                        new RequestState.Delivery(8, "minecraft:iron_axe", 9, "", 120)),
                new RequestState.Limits(2, 4, 3, 8, 1, 6),
                new RequestState.Notice("citymustgrow.requests.placed", "minecraft:iron_pickaxe", 6));
        var buffer = buffer();

        RequestState.CODEC.encode(buffer, state);

        assertThat(RequestState.CODEC.decode(buffer)).isEqualTo(state);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(state.deliveries().getFirst().ready()).isTrue();
        assertThat(state.deliveries().getLast().ready()).isFalse();
        assertThat(state.notice().done()).isTrue();
    }

    @Test
    void a_closed_screen_and_a_refusal_survive_the_wire() {
        var buffer = buffer();
        RequestState.CODEC.encode(buffer, RequestState.CLOSED);
        assertThat(RequestState.CODEC.decode(buffer)).isEqualTo(RequestState.CLOSED);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(new RequestState.Notice("citymustgrow.requests.refused.queue_full", "", 0).done()).isFalse();
        assertThat(RequestState.Notice.NONE.present()).isFalse();
    }

    @Test
    void actions_survive_the_wire() {
        var buffer = buffer();
        var place = RequestAction.place("minecraft:iron_pickaxe", 3, "minecraft:mending");
        var collect = RequestAction.collect(42);

        RequestAction.CODEC.encode(buffer, place);
        RequestAction.CODEC.encode(buffer, collect);
        RequestClose.CODEC.encode(buffer, RequestClose.INSTANCE);

        assertThat(RequestAction.CODEC.decode(buffer)).isEqualTo(place);
        assertThat(RequestAction.CODEC.decode(buffer)).isEqualTo(collect);
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void an_unknown_action_kind_or_a_huge_list_is_refused_when_decoding() {
        var bad = buffer();
        bad.writeVarInt(9);
        assertThatThrownBy(() -> RequestAction.CODEC.decode(bad)).isInstanceOf(IllegalArgumentException.class);

        var huge = buffer();
        huge.writeBoolean(true);
        huge.writeUtf("p");
        huge.writeVarInt(1);
        MarketOffer.Anchor.CODEC.encode(huge, new MarketOffer.Anchor(0, 0, 0, 1));
        huge.writeVarLong(0);
        huge.writeVarInt(Wire.MAX_LIST + 1);
        assertThatThrownBy(() -> RequestState.CODEC.decode(huge)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void every_requests_channel_is_versioned() {
        assertThat(List.of(RequestState.TYPE.id(), RequestAction.TYPE.id(), RequestClose.TYPE.id()))
                .allMatch(id -> id.getPath().endsWith("/v" + ProtocolVersion.CURRENT));
    }
}
