package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class GovernPayloadsTest {

    static GovernPanel panel() {
        return new GovernPanel("Coroa", "Rita", 12, false, 47, "calm",
                List.of(new GovernPanel.Mood("food", 2), new GovernPanel.Mood("taxes", -2), new GovernPanel.Mood("wages", -3)),
                "medium", "rationing", 3, 14, 3, 5, 11, 9, 37,
                List.of(new GovernPanel.Line(11, "realm_riot", 12), new GovernPanel.Line(3, "realm_founded", 10)));
    }

    @Test
    void a_kings_panel_survives_the_wire() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        GovernPanel.CODEC.encode(buffer, panel());
        assertThat(GovernPanel.CODEC.decode(buffer)).isEqualTo(panel());
        assertThat(buffer.readableBytes()).isZero();
        assertThat(panel().trend()).isEqualTo(-3);
    }

    @Test
    void what_a_king_does_survives_the_wire() {
        for (var act : List.of(GovernAct.open(), new GovernAct(GovernAct.Action.TAX, "high"),
                new GovernAct(GovernAct.Action.DECREE, "martial_law"), GovernAct.of(GovernAct.Action.GARRISON))) {
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            GovernAct.CODEC.encode(buffer, act);
            assertThat(GovernAct.CODEC.decode(buffer)).isEqualTo(act);
            assertThat(buffer.readableBytes()).isZero();
        }
        assertThat(GovernPanel.TYPE.id().getPath()).endsWith("/v" + ProtocolVersion.CURRENT);
    }
}
