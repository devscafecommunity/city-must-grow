package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class HandPayloadsTest {

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    static HandView plan() {
        return new HandView(true, true, "Pedra Alta", 100, 64, -200,
                List.of(new HandView.Edge(52, -200), new HandView.Edge(148, -200), new HandView.Edge(100, -152)),
                List.of(new HandView.LotLine("citymustgrow:house", HandView.LotKind.BUILT, 110, 64, -190, 7, 7,
                                "citymustgrow:improved_house", true, false),
                        new HandView.LotLine("citymustgrow:town_hall", HandView.LotKind.UNDERWAY, 95, 64, -205, 11, 11, "", false, false)),
                List.of(new HandView.ZoneLine(HandView.ZoneKind.FARMLAND, 120, -230, 140, -210),
                        new HandView.ZoneLine(HandView.ZoneKind.KEEP_CLEAR, 90, -180, 99, -170)),
                new HandView.PinLine("citymustgrow:forge", true, 80, -220, false, 0, 0, true),
                List.of("citymustgrow:house", "citymustgrow:forge"),
                List.of(new HandView.NeedLine("citymustgrow:shelter", true, "citymustgrow:house"),
                        new HandView.NeedLine("citymustgrow:faith", false, "")),
                List.of(new HandView.RoadLine(100, -200, 130, -200, 40)),
                List.of(new HandView.WhyLine("citymustgrow:forge", "cannot_afford")), "DONE");
    }

    @Test
    void the_village_s_plan_survives_the_wire_whole() {
        var buffer = buffer();

        HandView.CODEC.encode(buffer, plan());

        assertThat(HandView.CODEC.decode(buffer)).isEqualTo(plan());
        assertThat(buffer.readableBytes()).isZero();
        var none = buffer();
        HandView.CODEC.encode(none, HandView.NONE);
        assertThat(HandView.CODEC.decode(none)).isEqualTo(HandView.NONE);
    }

    @Test
    void the_plan_opens_or_only_refreshes_and_carries_the_last_ruling() {
        assertThat(plan().opening(false).open()).isFalse();
        assertThat(plan().opening(false).opening(true)).isEqualTo(plan());
        assertThat(plan().ruled("OVERLAPS").verdict()).isEqualTo("OVERLAPS");
        assertThat(plan().lots().getFirst().contains(110, -190)).isTrue();
        assertThat(plan().lots().getFirst().contains(117, -190)).isFalse();
        assertThat(plan().zones().getFirst().contains(140, -210)).isTrue();
        assertThat(plan().pin().pinned()).isTrue();
        assertThat(HandView.PinLine.NONE.pinned()).isFalse();
    }

    @Test
    void every_order_survives_the_wire() {
        var acts = List.of(HandAct.refresh(), HandAct.markZone(HandView.ZoneKind.WORKSHOP, 1, 2, 3, 4), HandAct.clearZone(5, 6),
                HandAct.pin("citymustgrow:forge", true, 7, 8), HandAct.unpin(), HandAct.prioritise("citymustgrow:food", -1),
                HandAct.resetPriorities(), HandAct.demolish(9, 10), HandAct.upgrade(11, 12), HandAct.road(1, 1, 20, 20),
                HandAct.cancelRoad(2));
        assertThat(acts).extracting(HandAct::action).containsExactly(HandAct.Action.values());
        for (var act : acts) {
            var buffer = buffer();
            HandAct.CODEC.encode(buffer, act);
            assertThat(HandAct.CODEC.decode(buffer)).isEqualTo(act);
            assertThat(buffer.readableBytes()).isZero();
        }
    }

    @Test
    void a_bad_order_a_huge_lot_or_a_runaway_edge_is_refused_or_held_in() {
        var act = buffer();
        act.writeVarInt(HandAct.Action.values().length);
        assertThatThrownBy(() -> HandAct.CODEC.decode(act)).isInstanceOf(IllegalArgumentException.class);

        var lot = buffer();
        HandView.LotLine.CODEC.encode(lot, new HandView.LotLine("x", HandView.LotKind.PLOT, 0, 0, 0, 5000, 3, "", false, false));
        assertThat(HandView.LotLine.CODEC.decode(lot).width()).isEqualTo(HandView.MAX_SIDE);

        var zone = buffer();
        HandView.ZoneLine.CODEC.encode(zone, new HandView.ZoneLine(HandView.ZoneKind.FARMLAND, 0, 0, 100_000, 100_000));
        assertThat(HandView.ZoneLine.CODEC.decode(zone).maxX()).isEqualTo(HandView.MAX_ZONE);

        var edge = buffer();
        edge.writeBoolean(true);
        edge.writeBoolean(true);
        edge.writeUtf("x");
        edge.writeInt(0);
        edge.writeInt(0);
        edge.writeInt(0);
        edge.writeVarInt(HandView.MAX_EDGE + 1);
        assertThatThrownBy(() -> HandView.CODEC.decode(edge)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_zone_kinds_are_the_core_s_and_the_channels_carry_the_protocol_version() {
        assertThat(HandView.ZoneKind.values()).extracting(Enum::name)
                .containsExactly("RESIDENTIAL", "FARMLAND", "WORKSHOP", "KEEP_CLEAR");
        assertThat(List.of(HandView.TYPE.id(), HandAct.TYPE.id())).allMatch(id -> id.getPath().endsWith("/v" + ProtocolVersion.CURRENT));
        assertThat(ProtocolVersion.CURRENT).isEqualTo(40);
    }
}
