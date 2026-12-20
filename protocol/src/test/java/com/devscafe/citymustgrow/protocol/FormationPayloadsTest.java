package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.protocol.FormationCommand.Category;
import com.devscafe.citymustgrow.protocol.FormationCommand.Group;
import com.devscafe.citymustgrow.protocol.FormationCommand.Order;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** The formations' payloads (decision formacoes §4): an order from the menu, and the standing orders for the HUD. */
class FormationPayloadsTest {

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void every_order_to_every_group_survives_the_wire() {
        for (var group : Group.values()) {
            for (var order : Order.values()) {
                var buffer = buffer();
                var command = new FormationCommand(group, order);
                FormationCommand.CODEC.encode(buffer, command);
                assertThat(FormationCommand.CODEC.decode(buffer)).isEqualTo(command);
                assertThat(buffer.readableBytes()).isZero();
            }
        }
    }

    @Test
    void the_standing_orders_survive_the_wire() {
        var state = new FormationState(List.of(
                new FormationState.Line(Group.INFANTRY, 4, List.of(Order.HOLD, Order.SHIELD_WALL, Order.FIRE_AT_WILL, Order.MOUNT)),
                new FormationState.Line(Group.RANGED, 2, List.of(Order.FOLLOW, Order.LOOSE, Order.HOLD_FIRE, Order.DISMOUNT))));
        var buffer = buffer();
        FormationState.CODEC.encode(buffer, state);
        assertThat(FormationState.CODEC.decode(buffer)).isEqualTo(state);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(state.men()).isEqualTo(6);
        assertThat(FormationState.NONE.men()).isZero();
    }

    @Test
    void a_line_holds_one_class_and_one_standing_order_per_page() {
        assertThatThrownBy(() -> new FormationState.Line(Group.ALL, 1, List.of(Order.HOLD, Order.LINE, Order.FIRE_AT_WILL, Order.MOUNT)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FormationState.Line(Group.RANGED, 1, List.of(Order.HOLD, Order.CHARGE, Order.FIRE_AT_WILL, Order.MOUNT)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FormationState.Line(Group.RANGED, -1, List.of(Order.HOLD, Order.LINE, Order.FIRE_AT_WILL, Order.MOUNT)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_menu_pages_hold_their_orders_in_order() {
        assertThat(Order.of(Category.MOVEMENT)).containsExactly(Order.FOLLOW, Order.HOLD, Order.CHARGE, Order.ADVANCE, Order.FALL_BACK);
        assertThat(Order.of(Category.FORMATION)).containsExactly(Order.LINE, Order.SHIELD_WALL, Order.LOOSE, Order.COLUMN, Order.WEDGE,
                Order.CIRCLE);
        assertThat(Order.of(Category.FIRE)).containsExactly(Order.FIRE_AT_WILL, Order.HOLD_FIRE);
        assertThat(Order.of(Category.RIDING)).containsExactly(Order.MOUNT, Order.DISMOUNT);
    }

    @Test
    void the_channels_are_versioned() {
        assertThat(FormationCommand.TYPE.id().getPath()).isEqualTo("formation_command/v" + ProtocolVersion.CURRENT);
        assertThat(FormationState.TYPE.id().getPath()).isEqualTo("formation_state/v" + ProtocolVersion.CURRENT);
    }
}
