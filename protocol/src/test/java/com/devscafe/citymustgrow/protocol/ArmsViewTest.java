package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class ArmsViewTest {

    static ArmsView view() {
        return new ArmsView(true, List.of(
                new ArmsView.Line("one_handed", 10, 6_500, 0, 1_400,
                        List.of(new ArmsView.Bonus("attack_speed", ArmsView.Unit.PERCENT, 5)),
                        List.of(new ArmsView.Bonus("attack_speed", ArmsView.Unit.PERCENT, 5))),
                new ArmsView.Line("shield", 20, 23_000, 0, 0, List.of(new ArmsView.Bonus("armor", ArmsView.Unit.POINTS, 3)), List.of())),
                new ArmsView.Hands("citymustgrow:arming_sword", "one_handed", "citymustgrow:dagger", "one_handed", true, false, false));
    }

    @Test
    void the_proficiencies_and_the_hands_survive_the_wire() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        ArmsView.CODEC.encode(buffer, view());
        assertThat(ArmsView.CODEC.decode(buffer)).isEqualTo(view());
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void a_bad_unit_is_refused() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeUtf("armor");
        buffer.writeVarInt(ArmsView.Unit.values().length);
        buffer.writeVarInt(1);
        assertThatThrownBy(() -> ArmsView.Bonus.CODEC.decode(buffer)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void a_gauge_is_full_at_the_top_and_never_past_it() {
        assertThat(view().lines().get(1).fraction()).isEqualTo(1.0);
        assertThat(new ArmsView.Line("bow", 1, 300, 100, 300, List.of(), List.of()).fraction()).isEqualTo(1 / 3.0);
        assertThat(new ArmsView.Line("bow", 1, 300, 900, 300, List.of(), List.of()).fraction()).isEqualTo(1.0);
        assertThat(ArmsView.Hands.EMPTY.mainItem()).isEmpty();
    }
}
