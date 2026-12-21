package com.devscafe.citymustgrow.common.cartography;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.cartography.Command;
import com.devscafe.citymustgrow.core.cartography.Zone;
import com.devscafe.citymustgrow.core.cartography.ZoneKind;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.protocol.HandAct;
import com.devscafe.citymustgrow.protocol.HandView;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class HandCommandsTest {

    private static final Position LOT = new Position(10, 70, 20);

    private static Optional<Command> of(HandAct act) {
        return HandCommands.of(act, 64, (x, z) -> x == 10 && z == 20 ? Optional.of(LOT) : Optional.empty());
    }

    @Test
    void every_order_asks_the_core_for_its_command() {
        assertThat(of(HandAct.refresh())).isEmpty();
        assertThat(of(HandAct.markZone(HandView.ZoneKind.WORKSHOP, 9, 1, 2, 5)))
                .contains(new Command.MarkZone(new Zone(ZoneKind.WORKSHOP, 2, 1, 9, 5)));
        assertThat(of(HandAct.clearZone(3, 4))).contains(new Command.ClearZone(3, 4));
        assertThat(of(HandAct.pin("citymustgrow:forge", true, 7, 8)))
                .contains(new Command.PinBuilding(ResourceId.parse("citymustgrow:forge"), Optional.of(new Position(7, 64, 8))));
        assertThat(of(HandAct.pin("citymustgrow:forge", false, 7, 8)))
                .contains(new Command.PinBuilding(ResourceId.parse("citymustgrow:forge"), Optional.empty()));
        assertThat(of(HandAct.unpin())).contains(new Command.Unpin());
        assertThat(of(HandAct.prioritise("citymustgrow:food", -5)))
                .contains(new Command.Prioritise(ResourceId.parse("citymustgrow:food"), -1));
        assertThat(of(HandAct.resetPriorities())).contains(new Command.ResetPriorities());
        assertThat(of(HandAct.road(1, 2, 30, 2))).contains(new Command.DrawRoad(new Position(1, 64, 2), new Position(30, 64, 2)));
        assertThat(of(HandAct.cancelRoad(2))).contains(new Command.CancelRoad(2));
    }

    @Test
    void an_order_on_a_building_finds_its_lot_by_the_corner_and_keeps_the_column_otherwise() {
        assertThat(of(HandAct.demolish(10, 20))).contains(new Command.Demolish(LOT));
        assertThat(of(HandAct.upgrade(10, 20))).contains(new Command.Upgrade(LOT));
        assertThat(of(HandAct.demolish(11, 20))).contains(new Command.Demolish(new Position(11, 64, 20)));
    }

    @Test
    void what_no_client_could_mean_asks_for_nothing() {
        assertThat(of(new HandAct(HandAct.Action.MARK_ZONE, "", 0, 0, 5, 5, ZoneKind.values().length))).isEmpty();
        assertThat(of(new HandAct(HandAct.Action.MARK_ZONE, "", 0, 0, 5, 5, -1))).isEmpty();
        assertThat(of(HandAct.pin("", false, 0, 0))).isEmpty();
        assertThat(of(HandAct.pin("Not An Id!", false, 0, 0))).isEmpty();
        assertThat(of(HandAct.prioritise("  ", 1))).isEmpty();
    }
}
