package com.devscafe.citymustgrow.common.formation;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.formation.Formations;
import com.devscafe.citymustgrow.core.formation.Ground;
import com.devscafe.citymustgrow.core.formation.Group;
import com.devscafe.citymustgrow.core.formation.Order;
import com.devscafe.citymustgrow.core.formation.Point;
import com.devscafe.citymustgrow.core.formation.TroopClass;
import com.devscafe.citymustgrow.protocol.FormationCommand;
import com.devscafe.citymustgrow.protocol.FormationState;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The formations' words on the wire are the core's, one for one, by name, order and page. */
class FormationWireTest {

    @Test
    void the_wire_groups_and_orders_are_the_cores_by_name_in_order() {
        assertThat(Arrays.stream(FormationCommand.Group.values()).map(Enum::name))
                .containsExactlyElementsOf(Arrays.stream(Group.values()).map(Enum::name).toList());
        assertThat(Arrays.stream(FormationCommand.Order.values()).map(Enum::name))
                .containsExactlyElementsOf(Arrays.stream(Order.values()).map(Enum::name).toList());
        assertThat(Arrays.stream(FormationCommand.Category.values()).map(Enum::name))
                .containsExactlyElementsOf(Arrays.stream(Order.Category.values()).map(Enum::name).toList());
        for (var order : FormationCommand.Order.values()) {
            assertThat(FormationWire.order(order).category().name()).isEqualTo(order.category().name());
            assertThat(FormationWire.order(FormationWire.order(order))).isEqualTo(order);
        }
        for (var group : FormationCommand.Group.values()) {
            assertThat(FormationWire.group(group).name()).isEqualTo(group.name());
        }
        // Every class of troops is a group the HUD can name.
        assertThat(Arrays.stream(TroopClass.values()).map(Enum::name)).allMatch(name -> FormationCommand.Group.valueOf(name) != null);
    }

    @Test
    void the_hud_is_told_one_line_per_class_with_men_and_its_standing_orders() {
        var ground = new Ground(new Point(0, 64, 0), 0);
        var formations = Formations.NEW.order(Group.INFANTRY, Order.HOLD, ground).order(Group.INFANTRY, Order.SHIELD_WALL, ground)
                .order(Group.RANGED, Order.HOLD_FIRE, ground);
        var state = FormationWire.state(formations, Map.of(TroopClass.INFANTRY, 3, TroopClass.RANGED, 2, TroopClass.CAVALRY, 0));
        assertThat(state.lines()).containsExactly(
                new FormationState.Line(FormationCommand.Group.INFANTRY, 3, List.of(FormationCommand.Order.HOLD,
                        FormationCommand.Order.SHIELD_WALL, FormationCommand.Order.FIRE_AT_WILL, FormationCommand.Order.MOUNT)),
                new FormationState.Line(FormationCommand.Group.RANGED, 2, List.of(FormationCommand.Order.FOLLOW,
                        FormationCommand.Order.LINE, FormationCommand.Order.HOLD_FIRE, FormationCommand.Order.MOUNT)));
        assertThat(FormationWire.state(formations, Map.of())).isEqualTo(FormationState.NONE);
    }
}
