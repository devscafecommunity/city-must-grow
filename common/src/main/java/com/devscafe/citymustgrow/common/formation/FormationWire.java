package com.devscafe.citymustgrow.common.formation;

import com.devscafe.citymustgrow.core.formation.Formations;
import com.devscafe.citymustgrow.core.formation.Group;
import com.devscafe.citymustgrow.core.formation.Order;
import com.devscafe.citymustgrow.core.formation.TroopClass;
import com.devscafe.citymustgrow.protocol.FormationCommand;
import com.devscafe.citymustgrow.protocol.FormationState;
import java.util.Arrays;
import java.util.Map;

/** The formations' words between the core and the wire: the same names on both sides (a test holds them together). */
public final class FormationWire {

    private FormationWire() {
    }

    public static Group group(FormationCommand.Group group) {
        return Group.valueOf(group.name());
    }

    public static Order order(FormationCommand.Order order) {
        return Order.valueOf(order.name());
    }

    static FormationCommand.Order order(Order order) {
        return FormationCommand.Order.valueOf(order.name());
    }

    /** One line for each class that has men, with its standing orders. */
    public static FormationState state(Formations formations, Map<TroopClass, Integer> counts) {
        return new FormationState(Arrays.stream(TroopClass.values()).filter(troopClass -> counts.getOrDefault(troopClass, 0) > 0)
                .map(troopClass -> new FormationState.Line(FormationCommand.Group.valueOf(troopClass.name()), counts.get(troopClass),
                        formations.of(troopClass).standing().stream().map(FormationWire::order).toList()))
                .toList());
    }
}
